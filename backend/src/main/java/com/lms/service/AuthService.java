package com.lms.service;

import com.lms.dto.AdminRegisterRequest;
import com.lms.dto.AuthResponse;
import com.lms.dto.ChangePasswordRequest;
import com.lms.dto.LoginRequest;
import com.lms.dto.RegisterRequest;
import com.lms.dto.SuperAdminSetupRequest;
import com.lms.dto.TeacherRegisterRequest;
import com.lms.dto.UserResponse;
import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.exception.BadRequestException;
import com.lms.exception.ConflictException;
import com.lms.exception.ForbiddenException;
import com.lms.exception.ResourceNotFoundException;
import com.lms.exception.UnauthorizedException;
import com.lms.repository.UserRepository;
import com.lms.security.JwtUtils;
import com.lms.util.MobileNumberUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final TokenRevocationService tokenRevocationService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final LoginAttemptMonitorService loginAttemptMonitorService;
    private final UserService userService;

    @Value("${app.super-admin.mobile:9905340058}")
    private String configuredSuperAdminMobile;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtils jwtUtils,
                       TokenRevocationService tokenRevocationService,
                       NotificationService notificationService,
                       AuditLogService auditLogService,
                       LoginAttemptMonitorService loginAttemptMonitorService,
                       UserService userService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.tokenRevocationService = tokenRevocationService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.loginAttemptMonitorService = loginAttemptMonitorService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public boolean isSuperAdminInitialized() {
        return userRepository.countByRole(Role.SUPER_ADMIN) > 0;
    }

    /**
     * One-time initial provisioning of the single protected Super Administrator.
     * Enforces configured server-side authorized mobile number (9905340058), manual password entry,
     * and database-level singleton uniqueness lock to guarantee concurrency safety.
     */
    @Transactional
    public synchronized UserResponse setupSuperAdmin(SuperAdminSetupRequest request, String clientIp) {
        String normalizedMobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
        String authorizedMobile = MobileNumberUtils.normalizeAndValidate(configuredSuperAdminMobile);

        if (!normalizedMobile.equals(authorizedMobile)) {
            auditLogService.logAction(
                    normalizedMobile,
                    "SECURITY_ALERT_SUPER_ADMIN_UNAUTHORIZED_MOBILE",
                    "USER",
                    normalizedMobile,
                    "Rejected Super Admin setup attempt with unauthorized mobile number: " + normalizedMobile,
                    clientIp
            );
            throw new ForbiddenException("Unauthorized mobile number for Super Administrator setup.");
        }

        if (userRepository.countByRole(Role.SUPER_ADMIN) > 0) {
            auditLogService.logAction(
                    normalizedMobile,
                    "SECURITY_ALERT_DUPLICATE_SUPER_ADMIN_ATTEMPT",
                    "USER",
                    normalizedMobile,
                    "Blocked attempt to re-initialize already provisioned Super Administrator.",
                    clientIp
            );
            throw new ConflictException("Super Administrator account is already initialized. Initial setup is permanently disabled.");
        }

        if (request.getConfirmPassword() == null || !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and Confirm Password do not match.");
        }

        if (userRepository.existsByMobileNumber(normalizedMobile)) {
            throw new ConflictException("Mobile number is already registered.");
        }

        String displayName = (request.getName() != null && !request.getName().isBlank())
                ? request.getName().trim()
                : "Super Administrator";

        User superAdmin = new User(
                displayName,
                normalizedMobile,
                null,
                passwordEncoder.encode(request.getPassword()),
                Role.SUPER_ADMIN
        );
        superAdmin.setDepartment("University Administration");
        superAdmin.setDesignation("Super Administrator");
        superAdmin.setApprovalStatus(ApprovalStatus.APPROVED);
        superAdmin.setApprovedAt(LocalDateTime.now());
        superAdmin.setActive(true);
        superAdmin.setSuperAdminSingleton(1);

        try {
            User saved = userRepository.saveAndFlush(superAdmin);
            auditLogService.logAction(
                    saved.getMobileNumber(),
                    "SUPER_ADMIN_INITIALIZED",
                    "USER",
                    String.valueOf(saved.getId()),
                    "Single protected SUPER_ADMIN initialized cleanly via dedicated setup workflow.",
                    clientIp
            );
            notificationService.sendNotification(
                    saved,
                    "Super Administrator Account Activated",
                    "Your protected Super Administrator account (" + saved.getMobileNumber() + ") is active. Initial setup is now permanently locked.",
                    "ACCOUNT",
                    "/admin/dashboard.html"
            );
            return userService.mapToResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Super Administrator account already exists.");
        }
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String mobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
        String email = MobileNumberUtils.normalizeOptionalEmail(request.getEmail());

        if (request.getConfirmPassword() != null && !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and Confirm Password do not match.");
        }

        if (userRepository.existsByMobileNumber(mobile)) {
            throw new ConflictException("Mobile number is already registered: " + mobile);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered: " + email);
        }

        User user = new User(
                request.getName().trim(),
                mobile,
                email,
                passwordEncoder.encode(request.getPassword()),
                Role.STUDENT
        );
        user.setEnrollmentNumber(trimToNull(request.getEnrollmentNumber()));
        user.setUniversity(request.getUniversity() != null && !request.getUniversity().isBlank()
                ? request.getUniversity().trim()
                : "Galgotias University");
        user.setDepartment(trimToNull(request.getDepartment()));
        user.setCourseName(trimToNull(request.getCourseName()));
        user.setBranch(trimToNull(request.getBranch()));
        user.setSemester(trimToNull(request.getSemester()));
        user.setSection(trimToNull(request.getSection()));
        user.setAcademicYear(trimToNull(request.getAcademicYear()));
        user.setApprovalStatus(ApprovalStatus.PENDING);
        user.setActive(false);

        User saved = userRepository.save(user);

        auditLogService.logAction(
                saved.getMobileNumber(),
                "STUDENT_REGISTERED",
                "USER",
                String.valueOf(saved.getId()),
                "New student registration awaiting Super Admin approval (" + saved.getName() + ", Mobile: " + saved.getMobileNumber() + ")",
                null
        );
        notificationService.notifySuperAdmin(
                "New Student Registration",
                saved.getName() + " (Student ID: " + saved.getMobileNumber() + ") applied for student approval.",
                "ACCOUNT",
                "/admin/users.html"
        );

        return new AuthResponse(
                null,
                saved.getId(),
                saved.getName(),
                saved.getMobileNumber(),
                saved.getEmail(),
                saved.getRole().name(),
                saved.getProfessionalId(),
                saved.getEnrollmentNumber(),
                saved.getEmployeeId(),
                saved.getApprovalStatus().name()
        );
    }

    @Transactional
    public UserResponse registerTeacher(TeacherRegisterRequest request) {
        String mobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
        String email = MobileNumberUtils.normalizeOptionalEmail(request.getEmail());
        String employeeId = trimToNull(request.getEmployeeId());

        if (request.getConfirmPassword() != null && !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and Confirm Password do not match.");
        }

        if (userRepository.existsByMobileNumber(mobile)) {
            throw new ConflictException("Mobile number is already registered: " + mobile);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered: " + email);
        }
        if (employeeId != null && userRepository.existsByEmployeeId(employeeId)) {
            throw new ConflictException("Employee ID is already registered: " + employeeId);
        }

        User user = new User(
                request.getName().trim(),
                mobile,
                email,
                passwordEncoder.encode(request.getPassword()),
                Role.TEACHER
        );
        user.setEmployeeId(employeeId);
        user.setDepartment(trimToNull(request.getDepartment()));
        user.setDesignation(trimToNull(request.getDesignation()));
        user.setQualification(trimToNull(request.getQualification()));
        user.setSpecialization(trimToNull(request.getSpecialization()));
        user.setJoiningDate(request.getJoiningDate());
        user.setApprovalStatus(ApprovalStatus.PENDING);
        user.setActive(false);

        User saved = userRepository.save(user);

        auditLogService.logAction(
                saved.getMobileNumber(),
                "TEACHER_REGISTERED",
                "USER",
                String.valueOf(saved.getId()),
                "New teacher registration awaiting Super Admin approval (" + saved.getName() + ", Mobile: " + saved.getMobileNumber() + ")",
                null
        );
        notificationService.notifySuperAdmin(
                "New Teacher Registration",
                saved.getName() + " (Teacher ID: " + saved.getMobileNumber() + ") applied for faculty approval.",
                "ACCOUNT",
                "/admin/users.html"
        );

        return userService.mapToResponse(saved);
    }

    @Transactional
    public UserResponse registerAdmin(AdminRegisterRequest request) {
        throw new ForbiddenException("Public administrator self-registration is disabled.");
    }

    @Transactional
    public UserResponse createAdminByAdmin(AdminRegisterRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isSuperAdmin = auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        if (!isSuperAdmin) {
            throw new ForbiddenException("Only the Super Administrator can provision delegated administrator accounts.");
        }

        if (request.getConfirmPassword() != null && !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Passwords do not match");
        }

        String mobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
        String email = MobileNumberUtils.normalizeOptionalEmail(request.getEmail());

        if (userRepository.existsByMobileNumber(mobile)) {
            throw new ConflictException("Mobile number is already registered: " + mobile);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered: " + email);
        }

        User user = new User(
                request.getName().trim(),
                mobile,
                email,
                passwordEncoder.encode(request.getPassword()),
                Role.ADMIN
        );
        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setApprovedAt(LocalDateTime.now());
        user.setActive(true);
        user.setSuperAdminSingleton(null);

        User saved = userRepository.save(user);

        auditLogService.logAction(
                auth.getName(),
                "DELEGATED_ADMIN_CREATED",
                "USER",
                String.valueOf(saved.getId()),
                "Created delegated ADMIN account for " + saved.getName() + " (" + saved.getMobileNumber() + ")",
                null
        );

        return userService.mapToResponse(saved);
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedMobile;
        try {
            normalizedMobile = MobileNumberUtils.normalizeAndValidate(request.getMobileNumber());
        } catch (BadRequestException ex) {
            loginAttemptMonitorService.recordFailure(request.getMobileNumber(), "INVALID_MOBILE_FORMAT");
            throw new UnauthorizedException("Invalid mobile number or password");
        }

        User user = userRepository.findByMobileNumber(normalizedMobile).orElse(null);
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            loginAttemptMonitorService.recordFailure(normalizedMobile, "BAD_CREDENTIALS");
            throw new UnauthorizedException("Invalid mobile number or password");
        }

        if (user.getApprovalStatus() == ApprovalStatus.PENDING) {
            String roleName = user.getRole() == Role.TEACHER ? "teacher" : "student";
            throw new UnauthorizedException("Your " + roleName + " registration is pending approval by the Super Administrator.");
        }
        if (user.getApprovalStatus() == ApprovalStatus.REJECTED) {
            String roleName = user.getRole() == Role.TEACHER ? "teacher" : "student";
            throw new UnauthorizedException("Your " + roleName + " registration has been rejected. Please contact administration.");
        }

        if (!user.isActive()) {
            throw new UnauthorizedException("Account has been deactivated. Please contact administration.");
        }

        loginAttemptMonitorService.recordSuccess(normalizedMobile);

        String token = jwtUtils.generateToken(
                user.getMobileNumber(),
                user.getRole().name(),
                user.getTokenVersion(),
                request.isRememberMe()
        );

        auditLogService.logAction(
                user.getMobileNumber(),
                "LOGIN_SUCCESS",
                "AUTH",
                String.valueOf(user.getId()),
                "Authenticated login for role " + user.getRole().name(),
                null
        );

        return new AuthResponse(
                token,
                user.getId(),
                user.getName(),
                user.getMobileNumber(),
                user.getEmail(),
                user.getRole().name(),
                user.getDisplayId(),
                user.getEnrollmentNumber(),
                user.getEmployeeId(),
                user.getApprovalStatus().name()
        );
    }

    @Transactional
    public void changePassword(String principalMobile, ChangePasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match.");
        }

        User user = userRepository.findByLoginIdentifier(principalMobile)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            auditLogService.logAction(
                    user.getMobileNumber(),
                    "PASSWORD_CHANGE_FAILED",
                    "USER",
                    String.valueOf(user.getId()),
                    "Incorrect current password provided during password change attempt",
                    null
            );
            throw new BadRequestException("Current password is incorrect.");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);

        auditLogService.logAction(
                user.getMobileNumber(),
                "PASSWORD_CHANGED",
                "USER",
                String.valueOf(user.getId()),
                "User changed password cleanly; prior JWT sessions invalidated.",
                null
        );
        notificationService.sendNotification(
                user,
                "Password Updated",
                "Your password has been changed successfully. Please sign in again with your new password if prompted.",
                "SECURITY",
                "/pages/login.html"
        );
    }

    @Transactional
    public void logout(String loginIdentifier, String rawToken) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new UnauthorizedException("Invalid user session"));

        String tokenId = jwtUtils.getTokenIdFromToken(rawToken);
        LocalDateTime expiresAt = jwtUtils.getExpirationFromToken(rawToken);
        if (tokenId == null || expiresAt == null) {
            throw new UnauthorizedException("Invalid authentication token");
        }
        tokenRevocationService.revokeToken(user.getId(), tokenId, rawToken, expiresAt);
    }

    @Transactional
    public void logout(String loginIdentifier) {
        userRepository.findByLoginIdentifier(loginIdentifier).ifPresent(user -> {
            user.setTokenVersion(user.getTokenVersion() + 1);
            userRepository.save(user);
        });
    }

    public User getUserByLoginIdentifier(String identifier) {
        return userRepository.findByLoginIdentifier(identifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + identifier));
    }

    private String trimToNull(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        return val.trim();
    }
}
