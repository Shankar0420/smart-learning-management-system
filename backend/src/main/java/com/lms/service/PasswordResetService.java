package com.lms.service;

import com.lms.dto.MessageResponse;
import com.lms.dto.PasswordRecoveryResponse;
import com.lms.dto.ResetPasswordRequest;
import com.lms.entity.ApprovalStatus;
import com.lms.entity.PasswordResetToken;
import com.lms.entity.User;
import com.lms.exception.BadRequestException;
import com.lms.exception.ForbiddenException;
import com.lms.exception.ResourceNotFoundException;
import com.lms.repository.PasswordResetTokenRepository;
import com.lms.repository.UserRepository;
import com.lms.security.JwtUtils;
import com.lms.util.MobileNumberUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final PasswordResetTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public PasswordResetService(PasswordResetTokenRepository tokenRepository,
                                UserRepository userRepository,
                                PasswordEncoder passwordEncoder,
                                NotificationService notificationService,
                                AuditLogService auditLogService) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    /**
     * Submits a password recovery request by mobile number.
     * Because login does not use OTP verification, resetting requires Super Administrator manual identity
     * verification and approval before any temporary one-time reset token is issued.
     * Always returns a generic response to avoid revealing whether a mobile number exists.
     */
    public MessageResponse initiatePasswordReset(String rawMobile, String clientIp) {
        String normalizedMobile = MobileNumberUtils.normalizeAndValidate(rawMobile);

        Optional<User> userOpt = userRepository.findByMobileNumber(normalizedMobile);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (user.isActive() && user.getApprovalStatus() == ApprovalStatus.APPROVED) {
                tokenRepository.deleteByUser(user);
                PasswordResetToken pendingReq = new PasswordResetToken(user, clientIp);
                tokenRepository.save(pendingReq);

                auditLogService.logAction(
                        normalizedMobile,
                        "PASSWORD_RECOVERY_REQUESTED",
                        "PASSWORD_RESET",
                        String.valueOf(pendingReq.getId()),
                        "Manual password recovery requested for mobile " + normalizedMobile + "; awaiting Super Admin verification.",
                        clientIp
                );
                notificationService.notifySuperAdmin(
                        "Password Recovery Request",
                        user.getName() + " (" + normalizedMobile + ", " + user.getRole().name() + ") requested a manual password reset approval.",
                        "SECURITY",
                        "/admin/dashboard.html"
                );
                log.info("Password recovery request logged for user id {} awaiting manual Super Admin verification.", user.getId());
            }
        }

        return new MessageResponse(
                "If this mobile number is registered in Galgotias LMS, a password recovery request has been submitted for Super Administrator identity verification."
        );
    }

    @Transactional(readOnly = true)
    public List<PasswordRecoveryResponse> getAllRecoveryRequests() {
        return tokenRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(r -> mapToResponse(r, null))
                .collect(Collectors.toList());
    }

    /**
     * Super Administrator manually verifies user identity and approves the reset request,
     * storing ONLY the SHA-256 hash of a one-time temporary reset code in the database and returning
     * the one-time code once in this authenticated response for manual handoff.
     */
    public PasswordRecoveryResponse approveRecoveryRequest(Long requestId, String superAdminMobile) {
        User superAdmin = userRepository.findByLoginIdentifier(superAdminMobile)
                .orElseThrow(() -> new ResourceNotFoundException("Super Administrator not found"));
        if (!superAdmin.isSuperAdmin()) {
            throw new ForbiddenException("Only the Super Administrator can approve password recovery requests.");
        }

        PasswordResetToken req = tokenRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Password recovery request not found with id: " + requestId));

        if (req.isUsed() || PasswordResetToken.STATUS_USED.equals(req.getStatus())) {
            throw new BadRequestException("This recovery request has already been completed.");
        }

        String rawOneTimeCode = UUID.randomUUID().toString();
        String codeHash = JwtUtils.sha256Hex(rawOneTimeCode);

        req.setToken(null);
        req.setTokenHash(codeHash);
        req.setStatus(PasswordResetToken.STATUS_APPROVED);
        req.setApprovedBy(superAdmin);
        req.setApprovedAt(LocalDateTime.now());
        req.setExpiryDate(LocalDateTime.now().plusMinutes(30));
        req.setRejectionReason(null);
        req.setUsed(false);
        PasswordResetToken saved = tokenRepository.save(req);

        auditLogService.logAction(
                superAdmin.getMobileNumber(),
                "PASSWORD_RECOVERY_APPROVED",
                "PASSWORD_RESET",
                String.valueOf(saved.getId()),
                "Super Admin approved password recovery and issued hashed one-time reset token for user " + saved.getUser().getMobileNumber(),
                null
        );

        return mapToResponse(saved, rawOneTimeCode);
    }

    public PasswordRecoveryResponse rejectRecoveryRequest(Long requestId, String reason, String superAdminMobile) {
        User superAdmin = userRepository.findByLoginIdentifier(superAdminMobile)
                .orElseThrow(() -> new ResourceNotFoundException("Super Administrator not found"));
        if (!superAdmin.isSuperAdmin()) {
            throw new ForbiddenException("Only the Super Administrator can reject password recovery requests.");
        }

        PasswordResetToken req = tokenRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Password recovery request not found with id: " + requestId));

        req.setStatus(PasswordResetToken.STATUS_REJECTED);
        req.setApprovedBy(superAdmin);
        req.setApprovedAt(LocalDateTime.now());
        req.setRejectionReason((reason != null && !reason.isBlank()) ? reason.trim() : "Identity verification failed.");
        req.setUsed(true);
        PasswordResetToken saved = tokenRepository.save(req);

        auditLogService.logAction(
                superAdmin.getMobileNumber(),
                "PASSWORD_RECOVERY_REJECTED",
                "PASSWORD_RESET",
                String.valueOf(saved.getId()),
                "Rejected password recovery request for " + saved.getUser().getMobileNumber(),
                null
        );

        return mapToResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public boolean verifyToken(String token) {
        if (token == null || token.isBlank()) return false;
        Optional<PasswordResetToken> tokenOpt = resolveTokenRecord(token.trim());
        if (tokenOpt.isEmpty()) return false;

        PasswordResetToken resetToken = tokenOpt.get();
        return PasswordResetToken.STATUS_APPROVED.equals(resetToken.getStatus())
                && !resetToken.isUsed()
                && !resetToken.isExpired();
    }

    public MessageResponse resetPassword(ResetPasswordRequest request) {
        if (request.getToken() == null || request.getToken().isBlank()) {
            throw new BadRequestException("Password reset token is required");
        }
        if (request.getNewPassword() == null || request.getNewPassword().length() < 6) {
            throw new BadRequestException("New password must be at least 6 characters");
        }
        if (request.getConfirmPassword() != null && !request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match");
        }

        PasswordResetToken resetToken = resolveTokenRecord(request.getToken().trim())
                .orElseThrow(() -> new BadRequestException("Invalid, unapproved, or expired password reset token"));

        if (!PasswordResetToken.STATUS_APPROVED.equals(resetToken.getStatus())) {
            throw new BadRequestException("Password recovery request has not been verified by the Super Administrator.");
        }
        if (resetToken.isUsed()) {
            throw new BadRequestException("This password reset token has already been used");
        }
        if (resetToken.isExpired()) {
            throw new BadRequestException("This password reset token has expired. Please submit a new recovery request");
        }

        User user = resetToken.getUser();
        if (request.getMobileNumber() != null && !request.getMobileNumber().isBlank()) {
            String suppliedMobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
            if (!suppliedMobile.equals(user.getMobileNumber())) {
                throw new BadRequestException("Mobile number does not match the authorized recovery token");
            }
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);

        resetToken.setUsed(true);
        resetToken.setStatus(PasswordResetToken.STATUS_USED);
        resetToken.setTokenHash(null);
        resetToken.setToken(null);
        tokenRepository.save(resetToken);

        auditLogService.logAction(
                user.getMobileNumber(),
                "PASSWORD_RESET_COMPLETED",
                "PASSWORD_RESET",
                String.valueOf(resetToken.getId()),
                "Password updated via verified recovery token; prior JWTs revoked for mobile " + user.getMobileNumber(),
                null
        );
        notificationService.sendNotification(
                user,
                "Password Reset Successful",
                "Your password was reset successfully. All previous sessions have been signed out.",
                "SECURITY",
                "/pages/login.html"
        );
        notificationService.notifySuperAdmin(
                "Password Reset Completed",
                "User " + user.getName() + " (" + user.getMobileNumber() + ") completed an approved password reset.",
                "SECURITY",
                "/admin/dashboard.html"
        );

        return new MessageResponse("Your password has been successfully reset. You may now log in with your mobile number and new password.");
    }

    private Optional<PasswordResetToken> resolveTokenRecord(String rawToken) {
        String hash = JwtUtils.sha256Hex(rawToken);
        Optional<PasswordResetToken> byHash = tokenRepository.findByTokenHash(hash);
        if (byHash.isPresent()) {
            return byHash;
        }
        return tokenRepository.findByToken(rawToken);
    }

    private PasswordRecoveryResponse mapToResponse(PasswordResetToken r, String oneTimeCode) {
        PasswordRecoveryResponse res = new PasswordRecoveryResponse();
        res.setId(r.getId());
        res.setUserId(r.getUser().getId());
        res.setUserName(r.getUser().getName());
        res.setMobileNumber(r.getUser().getMobileNumber());
        res.setUserRole(r.getUser().getRole().name());
        res.setStatus(r.getStatus());
        res.setRequestedIp(r.getRequestedIp());
        res.setCreatedAt(r.getCreatedAt());
        res.setApprovedAt(r.getApprovedAt());
        res.setExpiryDate(r.getExpiryDate());
        if (r.getApprovedBy() != null) {
            res.setApprovedByName(r.getApprovedBy().getName());
        }
        res.setRejectionReason(r.getRejectionReason());
        res.setOneTimeResetCode(oneTimeCode);
        return res;
    }
}
