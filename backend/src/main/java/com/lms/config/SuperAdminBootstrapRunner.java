package com.lms.config;

import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.repository.UserRepository;
import com.lms.service.AuditLogService;
import com.lms.service.NotificationService;
import com.lms.util.MobileNumberUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Optional one-time headless bootstrapper for the single protected Super Administrator.
 * Runs ONLY when SUPER_ADMIN_INITIAL_PASSWORD is explicitly provided in environment variables
 * AND no SUPER_ADMIN account exists yet. When omitted, the dedicated one-time setup workflow
 * allows the administrator to choose their own password on first launch without any default password.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SuperAdminBootstrapRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Value("${app.super-admin.mobile:9905340058}")
    private String superAdminMobile;

    @Value("${app.super-admin.initial-password:}")
    private String superAdminInitialPassword;

    public SuperAdminBootstrapRunner(UserRepository userRepository,
                                     PasswordEncoder passwordEncoder,
                                     AuditLogService auditLogService,
                                     NotificationService notificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        String authorizedMobile = MobileNumberUtils.normalizeAndValidate(superAdminMobile);
        if (userRepository.countByRole(Role.SUPER_ADMIN) > 0) {
            log.info("Super Administrator account already initialized; bootstrap skipped.");
            return;
        }

        if (superAdminInitialPassword == null || superAdminInitialPassword.isBlank()) {
            log.info("No SUPER_ADMIN account provisioned yet and SUPER_ADMIN_INITIAL_PASSWORD is unset; awaiting one-time manual setup via the Super Admin setup page.");
            return;
        }

        if (userRepository.existsByMobileNumber(authorizedMobile)) {
            log.warn("Cannot bootstrap SUPER_ADMIN because mobile {} is already associated with an existing user.", authorizedMobile);
            return;
        }

        User superAdmin = new User(
                "Super Administrator",
                authorizedMobile,
                null,
                passwordEncoder.encode(superAdminInitialPassword),
                Role.SUPER_ADMIN
        );
        superAdmin.setDepartment("University Administration");
        superAdmin.setDesignation("Super Administrator");
        superAdmin.setApprovalStatus(ApprovalStatus.APPROVED);
        superAdmin.setActive(true);
        superAdmin.setSuperAdminSingleton(1);

        try {
            User saved = userRepository.saveAndFlush(superAdmin);
            auditLogService.logAction(
                    authorizedMobile,
                    "SUPER_ADMIN_BOOTSTRAPPED",
                    "USER",
                    String.valueOf(saved.getId()),
                    "Initial protected SUPER_ADMIN account provisioned via environment configuration",
                    "127.0.0.1"
            );
            notificationService.sendNotification(
                    saved,
                    "Super Administrator Initialized",
                    "Welcome to Galgotias LMS 3.0. Your protected Super Administrator account is active.",
                    "ACCOUNT",
                    "/admin/dashboard.html"
            );
            log.info("Initial protected SUPER_ADMIN provisioned via secure environment bootstrap.");
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent SUPER_ADMIN initialization detected; existing Super Administrator preserved.");
        }
    }
}
