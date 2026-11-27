package com.lms.service;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Monitors failed authentication attempts per mobile identifier and triggers
 * Super Administrator security alerts upon repeated failures.
 */
@Service
public class LoginAttemptMonitorService {

    private static final int ALERT_THRESHOLD = 3;

    private final Map<String, AtomicInteger> failureCounts = new ConcurrentHashMap<>();
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public LoginAttemptMonitorService(AuditLogService auditLogService,
                                      NotificationService notificationService) {
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    public void recordFailure(String identifier, String reason) {
        String key = (identifier != null && !identifier.isBlank()) ? identifier.trim() : "unknown";
        int attempts = failureCounts.computeIfAbsent(key, k -> new AtomicInteger(0)).incrementAndGet();

        auditLogService.logAction(
                key,
                "LOGIN_FAILED",
                "AUTH",
                key,
                "Failed login attempt #" + attempts + " (" + reason + ")",
                null
        );

        if (attempts >= ALERT_THRESHOLD && attempts % ALERT_THRESHOLD == 0) {
            auditLogService.logAction(
                    key,
                    "SECURITY_ALERT_FAILED_LOGINS",
                    "SECURITY",
                    key,
                    "Repeated failed login attempts detected (" + attempts + " attempts) for identifier " + key,
                    null
            );
            notificationService.notifySuperAdmin(
                    "Security Alert: Repeated Failed Logins",
                    "Detected " + attempts + " failed login attempts associated with mobile " + key + ".",
                    "SECURITY",
                    "/admin/dashboard.html"
            );
        }
    }

    public void recordSuccess(String identifier) {
        if (identifier != null && !identifier.isBlank()) {
            failureCounts.remove(identifier.trim());
        }
    }

    public void resetAll() {
        failureCounts.clear();
    }
}
