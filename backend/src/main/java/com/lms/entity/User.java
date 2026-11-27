package com.lms.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * User entity representing Super Administrator, Administrators, Teachers, and Students in Galgotias LMS 3.0.
 * Primary authentication & login identifier is the unique 10-digit mobileNumber while preserving immutable internal ID.
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    @Column(nullable = false, length = 100)
    private String name;

    @NotBlank(message = "Mobile number is required")
    @Pattern(regexp = "^\\d{10}$", message = "Mobile number must be exactly 10 numeric digits")
    @Column(name = "mobile_number", nullable = false, unique = true, length = 10)
    private String mobileNumber;

    @Email(message = "Email must be valid")
    @Column(nullable = true, unique = true)
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /**
     * Database-level singleton lock: set to 1 strictly for SUPER_ADMIN and NULL for all other roles.
     * Unique index guarantees at most one SUPER_ADMIN can ever exist even under concurrent requests.
     */
    @Column(name = "super_admin_singleton", unique = true)
    private Integer superAdminSingleton;

    @Column(unique = true)
    private String employeeId;

    @Column(unique = true)
    private String professionalId;

    @Column
    private String enrollmentNumber;

    @Column
    private String department;

    @Column(length = 150)
    private String university;

    @Column(name = "course_name", length = 100)
    private String courseName;

    @Column(length = 100)
    private String branch;

    @Column(length = 30)
    private String semester;

    @Column(length = 20)
    private String section;

    @Column(name = "academic_year", length = 30)
    private String academicYear;

    @Column
    private String phone;

    @Column
    private String designation;

    @Column
    private String qualification;

    @Column
    private String specialization;

    @Column
    private LocalDate joiningDate;

    @Column
    private String profilePhoto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_id")
    private User approvedBy;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private int tokenVersion = 1;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        syncSingletonAndPhone();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
        syncSingletonAndPhone();
    }

    private void syncSingletonAndPhone() {
        this.superAdminSingleton = (this.role == Role.SUPER_ADMIN) ? 1 : null;
        if (this.mobileNumber != null && !this.mobileNumber.isBlank()) {
            this.phone = this.mobileNumber;
        }
        if (this.email != null && this.email.isBlank()) {
            this.email = null;
        }
    }

    public User() {}

    public User(String name, String mobileNumber, String email, String password, Role role) {
        this.name = name;
        this.mobileNumber = mobileNumber;
        this.phone = mobileNumber;
        this.email = (email != null && !email.isBlank()) ? email.trim().toLowerCase() : null;
        this.password = password;
        this.role = role;
        this.superAdminSingleton = (role == Role.SUPER_ADMIN) ? 1 : null;
        this.approvalStatus = ApprovalStatus.APPROVED;
    }

    public boolean isSuperAdmin() {
        return this.role == Role.SUPER_ADMIN;
    }

    public boolean isAdminOrSuperAdmin() {
        return this.role == Role.SUPER_ADMIN || this.role == Role.ADMIN;
    }

    public String getDisplayId() {
        if (this.mobileNumber != null && !this.mobileNumber.isBlank()) {
            return this.mobileNumber;
        }
        return this.professionalId;
    }

    // Getters and Setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
        this.phone = mobileNumber;
    }

    public String getEmail() { return email; }
    public void setEmail(String email) {
        this.email = (email != null && !email.isBlank()) ? email.trim().toLowerCase() : null;
    }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public Role getRole() { return role; }
    public void setRole(Role role) {
        this.role = role;
        this.superAdminSingleton = (role == Role.SUPER_ADMIN) ? 1 : null;
    }

    public Integer getSuperAdminSingleton() { return superAdminSingleton; }
    public void setSuperAdminSingleton(Integer superAdminSingleton) { this.superAdminSingleton = superAdminSingleton; }

    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }

    public String getProfessionalId() { return professionalId; }
    public void setProfessionalId(String professionalId) { this.professionalId = professionalId; }

    public String getEnrollmentNumber() { return enrollmentNumber; }
    public void setEnrollmentNumber(String enrollmentNumber) { this.enrollmentNumber = enrollmentNumber; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public String getUniversity() { return university; }
    public void setUniversity(String university) { this.university = university; }

    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }

    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }

    public String getSemester() { return semester; }
    public void setSemester(String semester) { this.semester = semester; }

    public String getSection() { return section; }
    public void setSection(String section) { this.section = section; }

    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }

    public String getQualification() { return qualification; }
    public void setQualification(String qualification) { this.qualification = qualification; }

    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }

    public LocalDate getJoiningDate() { return joiningDate; }
    public void setJoiningDate(LocalDate joiningDate) { this.joiningDate = joiningDate; }

    public String getProfilePhoto() { return profilePhoto; }
    public void setProfilePhoto(String profilePhoto) { this.profilePhoto = profilePhoto; }

    public ApprovalStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(ApprovalStatus approvalStatus) { this.approvalStatus = approvalStatus; }

    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }

    public User getApprovedBy() { return approvedBy; }
    public void setApprovedBy(User approvedBy) { this.approvedBy = approvedBy; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public int getTokenVersion() { return tokenVersion; }
    public void setTokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
