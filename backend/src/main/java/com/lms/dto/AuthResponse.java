package com.lms.dto;

public class AuthResponse {

    private String token;
    private Long id;
    private String name;
    private String mobileNumber;
    private String email;
    private String role;
    private String professionalId;
    private String studentId;
    private String teacherId;
    private String enrollmentNumber;
    private String employeeId;
    private String approvalStatus;

    public AuthResponse() {}

    public AuthResponse(String token, Long id, String name, String email, String role) {
        this.token = token;
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
    }

    public AuthResponse(String token, Long id, String name, String mobileNumber, String email, String role,
                        String professionalId, String enrollmentNumber, String employeeId, String approvalStatus) {
        this.token = token;
        this.id = id;
        this.name = name;
        this.mobileNumber = mobileNumber;
        this.email = email;
        this.role = role;
        this.professionalId = professionalId;
        this.enrollmentNumber = enrollmentNumber;
        this.employeeId = employeeId;
        this.approvalStatus = approvalStatus;
        if ("STUDENT".equalsIgnoreCase(role)) {
            this.studentId = mobileNumber;
        } else if ("TEACHER".equalsIgnoreCase(role)) {
            this.teacherId = mobileNumber;
        }
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getProfessionalId() { return professionalId; }
    public void setProfessionalId(String professionalId) { this.professionalId = professionalId; }

    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }

    public String getTeacherId() { return teacherId; }
    public void setTeacherId(String teacherId) { this.teacherId = teacherId; }

    public String getEnrollmentNumber() { return enrollmentNumber; }
    public void setEnrollmentNumber(String enrollmentNumber) { this.enrollmentNumber = enrollmentNumber; }

    public String getEmployeeId() { return employeeId; }
    public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }

    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }
}
