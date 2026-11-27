package com.lms.service;

import com.lms.dto.AuditLogResponse;
import com.lms.entity.AuditLog;
import com.lms.entity.User;
import com.lms.repository.AuditLogRepository;
import com.lms.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public AuditLogService(AuditLogRepository auditLogRepository, UserRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAction(String actorIdentifier, String action, String entityType, String entityId, String details, String ipAddress) {
        try {
            User user = actorIdentifier != null ? userRepository.findByLoginIdentifier(actorIdentifier).orElse(null) : null;
            String mobile = (user != null && user.getMobileNumber() != null)
                    ? user.getMobileNumber()
                    : (actorIdentifier != null ? actorIdentifier : "SYSTEM");
            String emailOrIdentifier = (user != null && user.getEmail() != null && !user.getEmail().isBlank())
                    ? user.getEmail()
                    : mobile;

            AuditLog auditLog = new AuditLog(user, emailOrIdentifier, action, entityType, entityId, details, ipAddress);
            auditLog.setActorMobile(mobile);
            auditLogRepository.save(auditLog);
        } catch (Exception e) {
            log.warn("Failed to persist audit log: {}", e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getRecentLogs() {
        return auditLogRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getSecurityLogs() {
        return auditLogRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .filter(l -> l.getAction() != null && (
                        l.getAction().contains("SECURITY")
                                || l.getAction().contains("FAILED")
                                || l.getAction().contains("PASSWORD")
                                || l.getAction().contains("SUPER_ADMIN")
                                || l.getAction().contains("REJECTED")
                                || l.getAction().contains("DEACTIVATE")))
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private AuditLogResponse mapToResponse(AuditLog entry) {
        String actorLabel = entry.getActorMobile() != null ? entry.getActorMobile() : entry.getUserEmail();
        return new AuditLogResponse(
                entry.getId(),
                entry.getUser() != null ? entry.getUser().getId() : null,
                actorLabel,
                entry.getActorMobile(),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                entry.getDetails(),
                entry.getIpAddress(),
                entry.getCreatedAt()
        );
    }
}
