package com.lms.service;

import com.lms.dto.UserResponse;
import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.exception.BadRequestException;
import com.lms.exception.ConflictException;
import com.lms.exception.ForbiddenException;
import com.lms.exception.ResourceNotFoundException;
import com.lms.repository.UserRepository;
import com.lms.util.MobileNumberUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final ProfessionalIdService professionalIdService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public UserService(UserRepository userRepository,
                       ProfessionalIdService professionalIdService,
                       NotificationService notificationService,
                       AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.professionalIdService = professionalIdService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getUsersByRole(Role role) {
        return userRepository.findByRole(role).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getPendingTeachers() {
        return userRepository.findByRoleAndApprovalStatus(Role.TEACHER, ApprovalStatus.PENDING).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getPendingStudents() {
        return userRepository.findByRoleAndApprovalStatus(Role.STUDENT, ApprovalStatus.PENDING).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getApprovedTeachers() {
        return userRepository.findByRoleAndApprovalStatus(Role.TEACHER, ApprovalStatus.APPROVED).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getApprovedStudents() {
        return userRepository.findByRoleAndApprovalStatus(Role.STUDENT, ApprovalStatus.APPROVED).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> getRejectedUsers() {
        return userRepository.findByApprovalStatus(ApprovalStatus.REJECTED).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<UserResponse> searchUsers(String query) {
        if (query == null || query.trim().isEmpty()) {
            return getAllUsers();
        }
        return userRepository.searchUsers(query.trim()).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return mapToResponse(user);
    }

    private User requireSuperAdminActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ForbiddenException("Super Administrator authentication is required.");
        }
        boolean isSuperAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        if (!isSuperAdmin) {
            throw new ForbiddenException("Only the Super Administrator is authorized to perform this operation.");
        }
        return userRepository.findByLoginIdentifier(auth.getName()).orElse(null);
    }

    @Transactional
    public UserResponse approveTeacher(Long teacherId) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher not found with id: " + teacherId));

        if (user.getRole() != Role.TEACHER) {
            throw new BadRequestException("User with id " + teacherId + " is not a teacher");
        }

        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setActive(true);
        user.setApprovedAt(LocalDateTime.now());
        user.setApprovedBy(actor);
        user.setRejectionReason(null);

        // LMS 3.0 Teacher ID displayed across application matches unique 10-digit mobile number
        user.setProfessionalId(user.getMobileNumber());
        if (user.getEmployeeId() == null || user.getEmployeeId().isBlank()) {
            user.setEmployeeId(professionalIdService.generateNextId(Role.TEACHER));
        }

        User saved = userRepository.save(user);

        notificationService.sendNotification(
                saved,
                "Teacher Registration Approved",
                "Welcome to Galgotias LMS! Your faculty account (Teacher ID: " + saved.getMobileNumber() + ") is now active.",
                "ACCOUNT",
                "/teacher/dashboard.html"
        );
        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                "TEACHER_APPROVED",
                "USER",
                String.valueOf(saved.getId()),
                "Approved teacher " + saved.getName() + " (Teacher ID: " + saved.getMobileNumber() + ")",
                null
        );
        return mapToResponse(saved);
    }

    @Transactional
    public UserResponse rejectTeacher(Long teacherId) {
        return rejectTeacher(teacherId, null);
    }

    @Transactional
    public UserResponse rejectTeacher(Long teacherId, String reason) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(teacherId)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher not found with id: " + teacherId));

        if (user.getRole() != Role.TEACHER) {
            throw new BadRequestException("User with id " + teacherId + " is not a teacher");
        }

        String effectiveReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Application did not meet faculty verification criteria.";

        user.setApprovalStatus(ApprovalStatus.REJECTED);
        user.setActive(false);
        user.setApprovedAt(LocalDateTime.now());
        user.setApprovedBy(actor);
        user.setRejectionReason(effectiveReason);
        user.setTokenVersion(user.getTokenVersion() + 1);

        User saved = userRepository.save(user);

        notificationService.notifySuperAdmin(
                "Teacher Registration Rejected",
                "Rejected teacher registration for " + saved.getName() + " (" + saved.getMobileNumber() + "): " + effectiveReason,
                "ACCOUNT",
                "/admin/users.html"
        );
        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                "TEACHER_REJECTED",
                "USER",
                String.valueOf(saved.getId()),
                "Rejected teacher " + saved.getName() + " (" + saved.getMobileNumber() + "): " + effectiveReason,
                null
        );
        return mapToResponse(saved);
    }

    @Transactional
    public UserResponse approveStudent(Long studentId) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        if (user.getRole() != Role.STUDENT) {
            throw new BadRequestException("User with id " + studentId + " is not a student");
        }

        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setActive(true);
        user.setApprovedAt(LocalDateTime.now());
        user.setApprovedBy(actor);
        user.setRejectionReason(null);

        // LMS 3.0 Student ID displayed across application matches unique 10-digit mobile number
        user.setProfessionalId(user.getMobileNumber());

        if (user.getEnrollmentNumber() == null || user.getEnrollmentNumber().trim().isEmpty()) {
            user.setEnrollmentNumber("ENR" + Year.now().getValue() + String.format("%03d", user.getId()));
        }

        User saved = userRepository.save(user);

        notificationService.sendNotification(
                saved,
                "Student Registration Approved",
                "Congratulations! Your student account (Student ID: " + saved.getMobileNumber() + ") has been approved.",
                "ACCOUNT",
                "/student/dashboard.html"
        );
        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                "STUDENT_APPROVED",
                "USER",
                String.valueOf(saved.getId()),
                "Approved student " + saved.getName() + " (Student ID: " + saved.getMobileNumber() + ")",
                null
        );
        return mapToResponse(saved);
    }

    @Transactional
    public UserResponse rejectStudent(Long studentId) {
        return rejectStudent(studentId, null);
    }

    @Transactional
    public UserResponse rejectStudent(Long studentId, String reason) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        if (user.getRole() != Role.STUDENT) {
            throw new BadRequestException("User with id " + studentId + " is not a student");
        }

        String effectiveReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Application did not meet student admission verification criteria.";

        user.setApprovalStatus(ApprovalStatus.REJECTED);
        user.setActive(false);
        user.setApprovedAt(LocalDateTime.now());
        user.setApprovedBy(actor);
        user.setRejectionReason(effectiveReason);
        user.setTokenVersion(user.getTokenVersion() + 1);

        User saved = userRepository.save(user);

        notificationService.notifySuperAdmin(
                "Student Registration Rejected",
                "Rejected student registration for " + saved.getName() + " (" + saved.getMobileNumber() + "): " + effectiveReason,
                "ACCOUNT",
                "/admin/users.html"
        );
        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                "STUDENT_REJECTED",
                "USER",
                String.valueOf(saved.getId()),
                "Rejected student " + saved.getName() + " (" + saved.getMobileNumber() + "): " + effectiveReason,
                null
        );
        return mapToResponse(saved);
    }

    @Transactional
    public UserResponse setActiveStatus(Long userId, boolean active) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        // Protected Super Administrator cannot be deactivated, locked, or tampered with
        if (user.isSuperAdmin()) {
            throw new ForbiddenException("Protected Super Administrator account cannot be deactivated or modified.");
        }

        if (!active) {
            Authentication currentAuth = SecurityContextHolder.getContext().getAuthentication();
            if (currentAuth != null && user.getMobileNumber().equals(currentAuth.getName())) {
                throw new ForbiddenException("Administrators cannot deactivate their own active account.");
            }
        }

        user.setActive(active);
        if (!active) {
            user.setTokenVersion(user.getTokenVersion() + 1);
        }

        User saved = userRepository.save(user);
        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                active ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                "USER",
                String.valueOf(saved.getId()),
                (active ? "Activated" : "Deactivated") + " user " + saved.getName() + " (" + saved.getMobileNumber() + ")",
                null
        );
        return mapToResponse(saved);
    }

    /**
     * Authorized workflow for updating a student's or teacher's mobile number while keeping their internal primary key
     * and academic records intact and synchronously updating their displayed Student/Teacher ID.
     */
    @Transactional
    public UserResponse updateMobileNumber(Long userId, String rawNewMobile) {
        User actor = requireSuperAdminActor();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (user.isSuperAdmin()) {
            throw new ForbiddenException("Protected Super Administrator mobile identifier cannot be modified.");
        }

        String newMobile = MobileNumberUtils.normalizeAndValidate(rawNewMobile);
        if (!newMobile.equals(user.getMobileNumber()) && userRepository.existsByMobileNumber(newMobile)) {
            throw new ConflictException("Mobile number is already registered: " + newMobile);
        }

        String oldMobile = user.getMobileNumber();
        user.setMobileNumber(newMobile);
        user.setPhone(newMobile);
        if (user.getApprovalStatus() == ApprovalStatus.APPROVED && (user.getRole() == Role.STUDENT || user.getRole() == Role.TEACHER)) {
            user.setProfessionalId(newMobile);
        }
        user.setTokenVersion(user.getTokenVersion() + 1);
        User saved = userRepository.save(user);

        auditLogService.logAction(
                actor != null ? actor.getMobileNumber() : "SYSTEM",
                "USER_MOBILE_UPDATED",
                "USER",
                String.valueOf(saved.getId()),
                "Updated mobile & displayed ID from " + oldMobile + " to " + newMobile + " for user " + saved.getName(),
                null
        );
        return mapToResponse(saved);
    }

    public UserResponse getCurrentUserProfile(String loginIdentifier) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + loginIdentifier));
        return mapToResponse(user);
    }

    public UserResponse mapToResponse(User user) {
        UserResponse res = new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                user.getEmployeeId(),
                user.getDisplayId(),
                user.getEnrollmentNumber(),
                user.getDepartment(),
                user.getApprovalStatus() != null ? user.getApprovalStatus().name() : ApprovalStatus.APPROVED.name(),
                user.isActive(),
                user.getCreatedAt()
        );
        res.setMobileNumber(user.getMobileNumber());
        res.setPhone(user.getPhone() != null ? user.getPhone() : user.getMobileNumber());
        if (user.getRole() == Role.STUDENT) {
            res.setStudentId(user.getDisplayId());
        } else if (user.getRole() == Role.TEACHER) {
            res.setTeacherId(user.getDisplayId());
        }
        res.setUniversity(user.getUniversity());
        res.setCourseName(user.getCourseName());
        res.setBranch(user.getBranch());
        res.setSemester(user.getSemester());
        res.setSection(user.getSection());
        res.setAcademicYear(user.getAcademicYear());
        res.setDesignation(user.getDesignation());
        res.setQualification(user.getQualification());
        res.setSpecialization(user.getSpecialization());
        res.setJoiningDate(user.getJoiningDate());
        res.setApprovedAt(user.getApprovedAt());
        res.setRejectionReason(user.getRejectionReason());
        if (user.getApprovedBy() != null) {
            res.setApprovedByName(user.getApprovedBy().getName());
        }
        return res;
    }
}
