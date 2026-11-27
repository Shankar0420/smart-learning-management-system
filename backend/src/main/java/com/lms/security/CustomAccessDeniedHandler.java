package com.lms.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.lms.dto.ErrorResponse;
import com.lms.service.AuditLogService;
import com.lms.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Autowired
    @Lazy
    private AuditLogService auditLogService;

    @Autowired
    @Lazy
    private NotificationService notificationService;

    public CustomAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.getName() != null) ? auth.getName() : "anonymous";
        String path = request != null ? request.getRequestURI() : "unknown";

        if (auditLogService != null) {
            auditLogService.logAction(
                    actor,
                    "SECURITY_ALERT_UNAUTHORIZED_ACCESS",
                    "ENDPOINT",
                    path,
                    "Blocked unauthorized access attempt to " + path + " by " + actor,
                    request != null ? request.getRemoteAddr() : null
            );
        }
        if (notificationService != null && path.startsWith("/api/admin")) {
            notificationService.notifySuperAdmin(
                    "Security Alert: Unauthorized Access Attempt",
                    "User " + actor + " attempted unauthorized access to protected endpoint " + path,
                    "SECURITY",
                    "/admin/dashboard.html"
            );
        }

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(HttpStatus.FORBIDDEN.value());

        ErrorResponse errorResponse = new ErrorResponse(
                HttpStatus.FORBIDDEN.value(),
                "Access Denied: You do not have permission to access this resource"
        );

        objectMapper.writeValue(response.getOutputStream(), errorResponse);
    }
}
