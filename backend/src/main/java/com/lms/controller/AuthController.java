package com.lms.controller;

import com.lms.dto.AdminRegisterRequest;
import com.lms.dto.AuthResponse;
import com.lms.dto.ChangePasswordRequest;
import com.lms.dto.ForgotPasswordRequest;
import com.lms.dto.LoginRequest;
import com.lms.dto.MessageResponse;
import com.lms.dto.RegisterRequest;
import com.lms.dto.ResetPasswordRequest;
import com.lms.dto.SuperAdminSetupRequest;
import com.lms.dto.TeacherRegisterRequest;
import com.lms.dto.UserResponse;
import com.lms.exception.ForbiddenException;
import com.lms.exception.UnauthorizedException;
import com.lms.service.AuthService;
import com.lms.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/super-admin/status")
    public ResponseEntity<Map<String, Boolean>> getSuperAdminStatus() {
        return ResponseEntity.ok(Map.of("initialized", authService.isSuperAdminInitialized()));
    }

    @PostMapping("/super-admin/setup")
    public ResponseEntity<UserResponse> setupSuperAdmin(@Valid @RequestBody SuperAdminSetupRequest request,
                                                        HttpServletRequest httpRequest) {
        String ip = httpRequest != null ? httpRequest.getRemoteAddr() : null;
        UserResponse response = authService.setupSuperAdmin(request, ip);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping("/register-teacher")
    public ResponseEntity<UserResponse> registerTeacher(@Valid @RequestBody TeacherRegisterRequest request) {
        UserResponse response = authService.registerTeacher(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    @PostMapping("/register-admin")
    public ResponseEntity<UserResponse> registerAdmin(@Valid @RequestBody AdminRegisterRequest request) {
        throw new ForbiddenException("Public administrator self-registration is disabled.");
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/change-password")
    public ResponseEntity<MessageResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                          @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new UnauthorizedException("Authentication is required to change password");
        }
        authService.changePassword(userDetails.getUsername(), request);
        return ResponseEntity.ok(new MessageResponse("Password changed successfully. Please sign in again with your new password."));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletRequest request,
                                                  @AuthenticationPrincipal UserDetails userDetails) {
        String authHeader = request.getHeader("Authorization");
        String token = (StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer "))
                ? authHeader.substring(7).trim()
                : null;
        if (userDetails == null || token == null || token.isEmpty()) {
            throw new UnauthorizedException("Valid authentication token is required to logout");
        }
        authService.logout(userDetails.getUsername(), token);
        return ResponseEntity.ok(new MessageResponse("Logged out successfully"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                                          HttpServletRequest httpRequest) {
        String ip = httpRequest != null ? httpRequest.getRemoteAddr() : null;
        return ResponseEntity.ok(passwordResetService.initiatePasswordReset(request.getMobileNumber(), ip));
    }

    @GetMapping("/verify-reset-token")
    public ResponseEntity<Map<String, Boolean>> verifyResetToken(@RequestParam("token") String token) {
        boolean valid = passwordResetService.verifyToken(token);
        return ResponseEntity.ok(Collections.singletonMap("valid", valid));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.resetPassword(request));
    }
}
