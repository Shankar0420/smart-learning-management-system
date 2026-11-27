package com.lms.controller;

import com.lms.dto.AdminDashboardResponse;
import com.lms.dto.AdminRegisterRequest;
import com.lms.dto.CourseResponse;
import com.lms.dto.NotificationResponse;
import com.lms.dto.PasswordRecoveryResponse;
import com.lms.dto.RejectionRequest;
import com.lms.dto.UserResponse;
import com.lms.entity.Role;
import com.lms.service.AdminControlCenterService;
import com.lms.service.AuthService;
import com.lms.service.CourseService;
import com.lms.service.DashboardService;
import com.lms.service.NotificationService;
import com.lms.service.PasswordResetService;
import com.lms.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
public class AdminController {

    private final DashboardService dashboardService;
    private final UserService userService;
    private final CourseService courseService;
    private final AuthService authService;
    private final AdminControlCenterService controlCenterService;
    private final PasswordResetService passwordResetService;
    private final NotificationService notificationService;

    public AdminController(DashboardService dashboardService,
                           UserService userService,
                           CourseService courseService,
                           AuthService authService,
                           AdminControlCenterService controlCenterService,
                           PasswordResetService passwordResetService,
                           NotificationService notificationService) {
        this.dashboardService = dashboardService;
        this.userService = userService;
        this.courseService = courseService;
        this.authService = authService;
        this.controlCenterService = controlCenterService;
        this.passwordResetService = passwordResetService;
        this.notificationService = notificationService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardResponse> getDashboard() {
        return ResponseEntity.ok(dashboardService.getAdminDashboard());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/users")
    public ResponseEntity<List<UserResponse>> getAllUsers(@RequestParam(required = false) String q) {
        if (q != null && !q.trim().isEmpty()) {
            return ResponseEntity.ok(userService.searchUsers(q));
        }
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/users/search")
    public ResponseEntity<List<UserResponse>> searchUsers(@RequestParam("q") String query) {
        return ResponseEntity.ok(userService.searchUsers(query));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/users/rejected")
    public ResponseEntity<List<UserResponse>> getRejectedUsers() {
        return ResponseEntity.ok(userService.getRejectedUsers());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/registrations")
    public ResponseEntity<Map<String, Object>> getRegistrationsOverview() {
        return ResponseEntity.ok(controlCenterService.getRegistrationsOverview());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/students")
    public ResponseEntity<List<UserResponse>> getStudents() {
        return ResponseEntity.ok(userService.getUsersByRole(Role.STUDENT));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/students/pending")
    public ResponseEntity<List<UserResponse>> getPendingStudents() {
        return ResponseEntity.ok(userService.getPendingStudents());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/students/{id}/approve")
    public ResponseEntity<UserResponse> approveStudent(@PathVariable Long id) {
        return ResponseEntity.ok(userService.approveStudent(id));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/students/{id}/reject")
    public ResponseEntity<UserResponse> rejectStudent(@PathVariable Long id,
                                                      @RequestBody(required = false) RejectionRequest body) {
        String reason = body != null ? body.getReason() : null;
        return ResponseEntity.ok(userService.rejectStudent(id, reason));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/teachers")
    public ResponseEntity<List<UserResponse>> getTeachers() {
        return ResponseEntity.ok(userService.getUsersByRole(Role.TEACHER));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/teachers/pending")
    public ResponseEntity<List<UserResponse>> getPendingTeachers() {
        return ResponseEntity.ok(userService.getPendingTeachers());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/teachers/{id}/approve")
    public ResponseEntity<UserResponse> approveTeacher(@PathVariable Long id) {
        return ResponseEntity.ok(userService.approveTeacher(id));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/teachers/{id}/reject")
    public ResponseEntity<UserResponse> rejectTeacher(@PathVariable Long id,
                                                      @RequestBody(required = false) RejectionRequest body) {
        String reason = body != null ? body.getReason() : null;
        return ResponseEntity.ok(userService.rejectTeacher(id, reason));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/users/{id}/activate")
    public ResponseEntity<UserResponse> activateUser(@PathVariable Long id) {
        return ResponseEntity.ok(userService.setActiveStatus(id, true));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/users/{id}/deactivate")
    public ResponseEntity<UserResponse> deactivateUser(@PathVariable Long id) {
        return ResponseEntity.ok(userService.setActiveStatus(id, false));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PutMapping("/users/{id}/mobile")
    public ResponseEntity<UserResponse> updateUserMobile(@PathVariable Long id,
                                                         @RequestBody Map<String, String> payload) {
        return ResponseEntity.ok(userService.updateMobileNumber(id, payload != null ? payload.get("mobileNumber") : null));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/administrators")
    public ResponseEntity<List<UserResponse>> getAdministrators() {
        List<UserResponse> admins = new java.util.ArrayList<>(userService.getUsersByRole(Role.SUPER_ADMIN));
        admins.addAll(userService.getUsersByRole(Role.ADMIN));
        return ResponseEntity.ok(admins);
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping("/administrators")
    public ResponseEntity<UserResponse> createAdministrator(@Valid @RequestBody AdminRegisterRequest request) {
        UserResponse response = authService.createAdminByAdmin(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/courses")
    public ResponseEntity<List<CourseResponse>> getAllCourses() {
        return ResponseEntity.ok(courseService.getAllCourses());
    }

    @GetMapping("/overview/academics")
    public ResponseEntity<Map<String, Object>> getAcademicOverview() {
        return ResponseEntity.ok(controlCenterService.getAcademicOverview());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/password-recovery")
    public ResponseEntity<List<PasswordRecoveryResponse>> getPasswordRecoveryRequests() {
        return ResponseEntity.ok(passwordResetService.getAllRecoveryRequests());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping("/password-recovery/{id}/approve")
    public ResponseEntity<PasswordRecoveryResponse> approvePasswordRecovery(@PathVariable Long id,
                                                                            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(passwordResetService.approveRecoveryRequest(id, userDetails.getUsername()));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @PostMapping("/password-recovery/{id}/reject")
    public ResponseEntity<PasswordRecoveryResponse> rejectPasswordRecovery(@PathVariable Long id,
                                                                           @RequestBody(required = false) RejectionRequest body,
                                                                           @AuthenticationPrincipal UserDetails userDetails) {
        String reason = body != null ? body.getReason() : null;
        return ResponseEntity.ok(passwordResetService.rejectRecoveryRequest(id, reason, userDetails.getUsername()));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/security-alerts")
    public ResponseEntity<List<NotificationResponse>> getSecurityAlerts() {
        return ResponseEntity.ok(notificationService.getSecurityAlertsForSuperAdmin());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/system/backup-status")
    public ResponseEntity<Map<String, Object>> getBackupStatus() {
        return ResponseEntity.ok(controlCenterService.getBackupStatus());
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @GetMapping("/system/health")
    public ResponseEntity<Map<String, Object>> getSystemHealth() {
        return ResponseEntity.ok(controlCenterService.getSystemHealth());
    }
}
