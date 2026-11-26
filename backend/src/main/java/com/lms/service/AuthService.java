package com.lms.service;

import com.lms.dto.AdminRegisterRequest;
import com.lms.dto.AuthResponse;
import com.lms.dto.LoginRequest;
import com.lms.dto.RegisterRequest;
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

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtils jwtUtils,
                       TokenRevocationService tokenRevocationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ConflictException("Email is already registered: " + request.getEmail());
        }

        User user = new User(
                request.getName().trim(),
                request.getEmail().trim(),
                passwordEncoder.encode(request.getPassword()),
                Role.STUDENT
        );
        // Student registrations require Admin approval before receiving an active account & ID
        user.setApprovalStatus(ApprovalStatus.PENDING);
        user.setActive(false);

        User saved = userRepository.save(user);

        // Pending accounts do NOT receive an active token until approved by Admin
        return new AuthResponse(
                null,
                saved.getId(),
                saved.getName(),
                saved.getEmail(),
                saved.getRole().name(),
                null,
                null,
                null
        );
    }

    @Transactional
    public UserResponse registerTeacher(TeacherRegisterRequest request) {
        String email = request.getEmail().trim();
        String employeeId = request.getEmployeeId().trim();

        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered: " + email);
        }

        if (userRepository.existsByEmployeeId(employeeId)) {
            throw new ConflictException("Employee ID is already registered: " + employeeId);
        }

        User user = new User(
                request.getName().trim(),
                email,
                passwordEncoder.encode(request.getPassword()),
                Role.TEACHER,
                employeeId,
                ApprovalStatus.PENDING
        );
        user.setActive(false);

        User saved = userRepository.save(user);

        return new UserResponse(
                saved.getId(),
                saved.getName(),
                saved.getEmail(),
                saved.getRole().name(),
                saved.getEmployeeId(),
                saved.getProfessionalId(),
                saved.getEnrollmentNumber(),
                saved.getDepartment(),
                saved.getApprovalStatus().name(),
                saved.isActive(),
                saved.getCreatedAt()
        );
    }

    @Transactional
    public UserResponse registerAdmin(AdminRegisterRequest request) {
        throw new ForbiddenException("Public administrator self-registration is disabled. An authorized administrator must create new administrator accounts.");
    }

    @Transactional
    public UserResponse createAdminByAdmin(AdminRegisterRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!isAdmin) {
            throw new ForbiddenException("Only authorized administrators can provision new administrator accounts.");
        }

        if (request.getConfirmPassword() != null && !request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Passwords do not match");
        }

        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered: " + email);
        }

        User user = new User(
                request.getName().trim(),
                email,
                passwordEncoder.encode(request.getPassword()),
                Role.ADMIN
        );
        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setActive(true);

        User saved = userRepository.save(user);

        return new UserResponse(
                saved.getId(),
                saved.getName(),
                saved.getEmail(),
                saved.getRole().name(),
                saved.getEmployeeId(),
                saved.getProfessionalId(),
                saved.getEnrollmentNumber(),
                saved.getDepartment(),
                saved.getApprovalStatus().name(),
                saved.isActive(),
                saved.getCreatedAt()
        );
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail().trim())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        // Check approval status before allowing access (for Teachers and Students)
        if (user.getApprovalStatus() == ApprovalStatus.PENDING) {
            String roleName = user.getRole() == Role.TEACHER ? "teacher" : "student";
            throw new UnauthorizedException("Your " + roleName + " registration is pending approval by an administrator.");
        }
        if (user.getApprovalStatus() == ApprovalStatus.REJECTED) {
            String roleName = user.getRole() == Role.TEACHER ? "teacher" : "student";
            throw new UnauthorizedException("Your " + roleName + " registration has been rejected. Please contact administration.");
        }

        if (!user.isActive()) {
            throw new UnauthorizedException("Account has been deactivated. Please contact admin.");
        }

        // Generate token bound to the current tokenVersion
        String token = jwtUtils.generateToken(user.getEmail(), user.getRole().name(), user.getTokenVersion());
        return new AuthResponse(
                token,
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.getProfessionalId(),
                user.getEnrollmentNumber(),
                user.getEmployeeId()
        );
    }

    @Transactional
    public void logout(String email, String rawToken) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid user session"));

        String tokenId = jwtUtils.getTokenIdFromToken(rawToken);
        LocalDateTime expiresAt = jwtUtils.getExpirationFromToken(rawToken);
        if (tokenId == null || expiresAt == null) {
            throw new UnauthorizedException("Invalid authentication token");
        }
        tokenRevocationService.revokeToken(user.getId(), tokenId, rawToken, expiresAt);
    }

    @Transactional
    public void logout(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            user.setTokenVersion(user.getTokenVersion() + 1);
            userRepository.save(user);
        });
    }

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }
}
