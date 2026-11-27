package com.lms.service;

import com.lms.dto.NotificationResponse;
import com.lms.entity.Notification;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.exception.ResourceNotFoundException;
import com.lms.repository.NotificationRepository;
import com.lms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    public List<NotificationResponse> getUserNotifications(String loginIdentifier) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + loginIdentifier));

        return notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<NotificationResponse> getSecurityAlertsForSuperAdmin() {
        Optional<User> superAdminOpt = userRepository.findFirstByRole(Role.SUPER_ADMIN);
        if (superAdminOpt.isEmpty()) {
            return List.of();
        }
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(superAdminOpt.get().getId()).stream()
                .filter(n -> "SECURITY".equalsIgnoreCase(n.getCategory()) || "SYSTEM".equalsIgnoreCase(n.getCategory()))
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public long getUnreadCount(String loginIdentifier) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + loginIdentifier));

        return notificationRepository.countByUserIdAndReadStatusFalse(user.getId());
    }

    @Transactional
    public void markAsRead(Long notificationId, String loginIdentifier) {
        Notification notif = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + notificationId));

        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + loginIdentifier));

        if (!notif.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Notification not found for current user");
        }

        notif.setReadStatus(true);
        notificationRepository.save(notif);
    }

    @Transactional
    public void markAllAsRead(String loginIdentifier) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + loginIdentifier));

        notificationRepository.markAllAsReadForUser(user.getId());
    }

    @Transactional
    public void sendNotification(User user, String title, String message, String category, String link) {
        if (user == null || user.getId() == null) {
            return;
        }
        Notification notification = new Notification(user, title, message, category, link);
        notificationRepository.save(notification);
    }

    /**
     * Dispatches a system-level notification to the single protected Super Administrator account.
     * Safely no-ops if the Super Administrator has not yet been provisioned.
     */
    @Transactional
    public void notifySuperAdmin(String title, String message, String category, String link) {
        userRepository.findFirstByRole(Role.SUPER_ADMIN)
                .ifPresent(superAdmin -> sendNotification(superAdmin, title, message, category, link));
    }

    private NotificationResponse mapToResponse(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getTitle(),
                n.getMessage(),
                n.getCategory(),
                n.isReadStatus(),
                n.getLink(),
                n.getCreatedAt()
        );
    }
}
