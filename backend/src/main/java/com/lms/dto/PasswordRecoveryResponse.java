package com.lms.dto;

import java.time.LocalDateTime;

public class PasswordRecoveryResponse {
    private Long id;
    private Long userId;
    private String userName;
    private String mobileNumber;
    private String userRole;
    private String status;
    private String requestedIp;
    private LocalDateTime createdAt;
    private LocalDateTime approvedAt;
    private LocalDateTime expiryDate;
    private String approvedByName;
    private String rejectionReason;
    /** Populated ONLY once inside the approve HTTP response for manual handoff; never stored in plaintext */
    private String oneTimeResetCode;

    public PasswordRecoveryResponse() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

    public String getUserRole() { return userRole; }
    public void setUserRole(String userRole) { this.userRole = userRole; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRequestedIp() { return requestedIp; }
    public void setRequestedIp(String requestedIp) { this.requestedIp = requestedIp; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }

    public LocalDateTime getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDateTime expiryDate) { this.expiryDate = expiryDate; }

    public String getApprovedByName() { return approvedByName; }
    public void setApprovedByName(String approvedByName) { this.approvedByName = approvedByName; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public String getOneTimeResetCode() { return oneTimeResetCode; }
    public void setOneTimeResetCode(String oneTimeResetCode) { this.oneTimeResetCode = oneTimeResetCode; }
}
