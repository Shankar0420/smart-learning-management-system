package com.lms.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Validates security-critical secrets before bean instantiation and database initialization
 * so misconfigured environments fail fast without logging sensitive values.
 */
@Component
public class SecurityPropertiesValidator implements BeanFactoryPostProcessor, EnvironmentAware, PriorityOrdered {

    private static final int MIN_JWT_SECRET_BYTES = 32;
    private static final int MIN_DISTINCT_SECRET_CHARS = 8;

    private static final Set<String> DISALLOWED_SECRETS_LOWER = Set.of(
            "25bb53358f5b0802fc764175bf9a54e542f97cbc46581daab084cf439ca6f177",
            "admin_secret_key_2026_galgotias",
            "admin_local_secret_key_2026",
            "replace_with_a_secure_random_secret",
            "your_jwt_secret_here",
            "change_me_in_production_to_a_random_key",
            "changeme",
            "secret",
            "jwt-secret",
            "default"
    );

    private Environment environment;

    @Value("${app.jwt.secret:}")
    private String jwtSecret;

    @Value("${app.admin.registration-key:}")
    private String adminRegistrationKey;

    @Value("${app.super-admin.mobile:9905340058}")
    private String superAdminMobile;

    @Value("${app.super-admin.initial-password:}")
    private String superAdminInitialPassword;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        if (environment != null) {
            try {
                this.jwtSecret = environment.getProperty("app.jwt.secret", "");
            } catch (IllegalArgumentException ex) {
                // Occurs if a profile sets app.jwt.secret=${JWT_SECRET} without a ':' fallback while JWT_SECRET is unset
                this.jwtSecret = "";
            }
            try {
                this.adminRegistrationKey = environment.getProperty("app.admin.registration-key", "");
            } catch (IllegalArgumentException ex) {
                this.adminRegistrationKey = "";
            }
            try {
                this.superAdminMobile = environment.getProperty("app.super-admin.mobile", "9905340058");
            } catch (IllegalArgumentException ex) {
                this.superAdminMobile = "9905340058";
            }
            try {
                this.superAdminInitialPassword = environment.getProperty("app.super-admin.initial-password", "");
            } catch (IllegalArgumentException ex) {
                this.superAdminInitialPassword = "";
            }
        }
        validateSecurityConfiguration();
    }

    @PostConstruct
    public void validateSecurityConfiguration() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "Startup aborted: JWT_SECRET (app.jwt.secret) must be configured via environment variables. "
                            + "On macOS run: export JWT_SECRET=\"$(openssl rand -base64 32)\""
            );
        }

        String trimmedJwtSecret = jwtSecret.trim();
        if (isPlaceholderOrDisallowed(trimmedJwtSecret)) {
            throw new IllegalStateException(
                    "Startup aborted: JWT_SECRET (app.jwt.secret) uses a placeholder, weak, or previously leaked default value."
            );
        }

        if (trimmedJwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException(
                    "Startup aborted: JWT_SECRET (app.jwt.secret) must be at least 32 bytes (256 bits) for HS256 signing."
            );
        }

        long distinctChars = trimmedJwtSecret.chars().distinct().count();
        if (distinctChars < MIN_DISTINCT_SECRET_CHARS) {
            throw new IllegalStateException(
                    "Startup aborted: JWT_SECRET (app.jwt.secret) does not have sufficient character entropy for HS256 signing."
            );
        }

        if (adminRegistrationKey != null && !adminRegistrationKey.isBlank()
                && isPlaceholderOrDisallowed(adminRegistrationKey.trim())) {
            throw new IllegalStateException(
                    "Startup aborted: app.admin.registration-key must not use a hardcoded or leaked default value."
            );
        }

        String normalizedSuperMobile = com.lms.util.MobileNumberUtils.normalizeBestEffort(superAdminMobile);
        if (!com.lms.util.MobileNumberUtils.isValidTenDigitMobile(normalizedSuperMobile)) {
            throw new IllegalStateException(
                    "Startup aborted: SUPER_ADMIN_MOBILE (app.super-admin.mobile) must be a valid 10-digit mobile number."
            );
        }

        if (superAdminInitialPassword != null && !superAdminInitialPassword.isBlank()) {
            String trimmedSuperPass = superAdminInitialPassword.trim();
            if (isPlaceholderOrDisallowed(trimmedSuperPass) || trimmedSuperPass.length() < 6) {
                throw new IllegalStateException(
                        "Startup aborted: SUPER_ADMIN_INITIAL_PASSWORD must be at least 6 characters and not a placeholder value."
                );
            }
        }
    }

    private boolean isPlaceholderOrDisallowed(String candidate) {
        String lower = candidate.toLowerCase(Locale.ROOT);
        if (DISALLOWED_SECRETS_LOWER.contains(lower)) {
            return true;
        }
        if (lower.startsWith("replace_with") || lower.startsWith("changeme")
                || (lower.startsWith("<") && lower.endsWith(">"))) {
            return true;
        }
        return false;
    }
}
