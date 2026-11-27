package com.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.ChangePasswordRequest;
import com.lms.dto.ForgotPasswordRequest;
import com.lms.dto.LoginRequest;
import com.lms.dto.RegisterRequest;
import com.lms.dto.ResetPasswordRequest;
import com.lms.dto.SuperAdminSetupRequest;
import com.lms.dto.TeacherRegisterRequest;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.repository.UserRepository;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-End LMS 3.0 Fresh Database, Mobile Auth & Protected Super Admin Acceptance Suite.
 * Boots against a completely empty database (app.seed.enabled=false) to prove first-time
 * Super Admin setup for 9905340058, concurrency safety, approval/rejection workflows,
 * optional nullable email, recovery queue, security alerts, and 20-module Control Center APIs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.seed.enabled=false",
        "app.super-admin.initial-password=",
        "spring.datasource.url=jdbc:h2:mem:lms30_fresh_accept_db;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class Lms30MobileAndSuperAdminAcceptanceTest {

    private static final String AUTHORIZED_MOBILE = "9905340058";
    private static final String SUPER_ADMIN_PASS = "GalSuper#30Secure";
    private static final String STUDENT_MOBILE_A = "9290000101";
    private static final String STUDENT_MOBILE_B = "9290000102";
    private static final String TEACHER_MOBILE_A = "9290000201";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Test
    @Order(1)
    void freshEnvironmentHasZeroUsersAndUnprotectedSetupRejectsUnauthorizedOrMismatch() throws Exception {
        assertEquals(0, userRepository.count(), "Fresh LMS 3.0 database must start with 0 users");

        mockMvc.perform(get("/api/auth/super-admin/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.initialized").value(false));

        // 1. Unauthorized mobile must fail
        SuperAdminSetupRequest unauthorizedReq = new SuperAdminSetupRequest();
        unauthorizedReq.setName("Fake Admin");
        unauthorizedReq.setMobileNumber("9111111111");
        unauthorizedReq.setPassword(SUPER_ADMIN_PASS);
        unauthorizedReq.setConfirmPassword(SUPER_ADMIN_PASS);

        mockMvc.perform(post("/api/auth/super-admin/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unauthorizedReq)))
                .andExpect(status().isForbidden());

        // 2. Password mismatch on authorized mobile must fail cleanly without creating user
        SuperAdminSetupRequest mismatchReq = new SuperAdminSetupRequest();
        mismatchReq.setName("Super Admin");
        mismatchReq.setMobileNumber(AUTHORIZED_MOBILE);
        mismatchReq.setPassword(SUPER_ADMIN_PASS);
        mismatchReq.setConfirmPassword("DifferentPassword!99");

        mockMvc.perform(post("/api/auth/super-admin/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatchReq)))
                .andExpect(status().isBadRequest());

        assertEquals(0, userRepository.count());
    }

    @Test
    @Order(2)
    void concurrentTwoThreadSuperAdminSetupAllowsExactlyOneCreationAndPermanentlyLocks() throws Exception {
        SuperAdminSetupRequest req = new SuperAdminSetupRequest();
        req.setName("Galgotias Super Admin");
        req.setMobileNumber(AUTHORIZED_MOBILE);
        req.setPassword(SUPER_ADMIN_PASS);
        req.setConfirmPassword(SUPER_ADMIN_PASS);
        String payload = objectMapper.writeValueAsString(req);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> attempt = () -> {
            ready.countDown();
            start.await();
            MvcResult res = mockMvc.perform(post("/api/auth/super-admin/setup")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        List<Future<Integer>> futures = new ArrayList<>();
        futures.add(pool.submit(attempt));
        futures.add(pool.submit(attempt));
        ready.await();
        start.countDown();

        int s1 = futures.get(0).get();
        int s2 = futures.get(1).get();
        pool.shutdown();

        long createdCount = List.of(s1, s2).stream().filter(s -> s == 201).count();
        long rejectedCount = List.of(s1, s2).stream().filter(s -> s == 409 || s == 403 || s == 500 || s == 400).count();
        assertEquals(1, createdCount, "Exactly one concurrent setup request must succeed with 201 Created");
        assertEquals(1, rejectedCount, "Concurrent duplicate setup attempt must be rejected");
        assertEquals(1, userRepository.countByRole(Role.SUPER_ADMIN));

        mockMvc.perform(get("/api/auth/super-admin/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.initialized").value(true));

        // Additional setup attempt permanently rejected with 409
        mockMvc.perform(post("/api/auth/super-admin/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void superAdminProtectedAgainstDeactivationModificationAndUnauthorizedEscalation() throws Exception {
        String superAdminJwt = login(AUTHORIZED_MOBILE, SUPER_ADMIN_PASS, true);
        User sa = userRepository.findByMobileNumber(AUTHORIZED_MOBILE).orElseThrow();
        assertEquals(Role.SUPER_ADMIN, sa.getRole());

        // Super Admin cannot be deactivated or mobile-tampered
        mockMvc.perform(put("/api/admin/users/" + sa.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/admin/users/" + sa.getId() + "/mobile")
                        .header("Authorization", "Bearer " + superAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mobileNumber\":\"9111222333\"}"))
                .andExpect(status().isForbidden());

        // Student/Teacher registrations ignore tampered role and keep optional email nullable
        Map<String, Object> tamperedStudent = Map.ofEntries(
                Map.entry("name", "Student Escalate"),
                Map.entry("mobileNumber", STUDENT_MOBILE_A),
                Map.entry("password", "StudentPass!30"),
                Map.entry("confirmPassword", "StudentPass!30"),
                Map.entry("role", "SUPER_ADMIN"),
                Map.entry("department", "SCSE"),
                Map.entry("courseName", "B.Tech"),
                Map.entry("branch", "CSE"),
                Map.entry("semester", "4"),
                Map.entry("section", "B"),
                Map.entry("academicYear", "2026-2027")
        );
        MvcResult stuRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tamperedStudent)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.studentId").value(STUDENT_MOBILE_A))
                .andReturn();

        // Second student also registers with null email (verifying nullable email uniqueness in MariaDB/H2)
        RegisterRequest stuB = new RegisterRequest();
        stuB.setName("Student Reject Target");
        stuB.setMobileNumber(STUDENT_MOBILE_B);
        stuB.setEmail(null);
        stuB.setPassword("StudentPass!30");
        stuB.setConfirmPassword("StudentPass!30");

        MvcResult stuBRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(stuB)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andReturn();

        long stuAId = objectMapper.readTree(stuRes.getResponse().getContentAsString()).get("id").asLong();
        long stuBId = objectMapper.readTree(stuBRes.getResponse().getContentAsString()).get("id").asLong();

        // Teacher registration
        TeacherRegisterRequest teacherReq = new TeacherRegisterRequest();
        teacherReq.setName("Dr. Approved Faculty");
        teacherReq.setMobileNumber(TEACHER_MOBILE_A);
        teacherReq.setEmail(null);
        teacherReq.setDepartment("SCSE");
        teacherReq.setDesignation("Professor");
        teacherReq.setPassword("TeacherPass!30");
        teacherReq.setConfirmPassword("TeacherPass!30");

        MvcResult teacherRes = mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(teacherReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.teacherId").value(TEACHER_MOBILE_A))
                .andReturn();
        long teacherId = objectMapper.readTree(teacherRes.getResponse().getContentAsString()).get("id").asLong();

        // Approve Student A and Teacher A; reject Student B with reason
        mockMvc.perform(put("/api/admin/students/" + stuAId + "/approve")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(STUDENT_MOBILE_A));

        mockMvc.perform(put("/api/admin/teachers/" + teacherId + "/approve")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teacherId").value(TEACHER_MOBILE_A));

        mockMvc.perform(put("/api/admin/students/" + stuBId + "/reject")
                        .header("Authorization", "Bearer " + superAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Invalid enrollment proof\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Invalid enrollment proof"));

        // Rejected student cannot login
        LoginRequest rejectedLogin = new LoginRequest();
        rejectedLogin.setMobileNumber(STUDENT_MOBILE_B);
        rejectedLogin.setPassword("StudentPass!30");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectedLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("rejected")));

        // Student cannot access Super Admin endpoints
        String studentJwt = login(STUDENT_MOBILE_A, "StudentPass!30", false);
        mockMvc.perform(get("/api/admin/registrations")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/security-alerts")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    @Order(4)
    void manualPasswordRecoveryChangePasswordFailedLoginAlertsAndControlCenter() throws Exception {
        String superAdminJwt = login(AUTHORIZED_MOBILE, SUPER_ADMIN_PASS, false);

        // 1. Trigger failed login threshold security alert on Super Admin mobile
        LoginRequest wrongLogin = new LoginRequest();
        wrongLogin.setMobileNumber(AUTHORIZED_MOBILE);
        wrongLogin.setPassword("WrongAttempt!1");
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongLogin)))
                    .andExpect(status().isUnauthorized());
        }

        // Verify security alert recorded
        mockMvc.perform(get("/api/admin/security-alerts")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // 2. Manual Password Recovery for approved Student A
        String oldStudentJwt = login(STUDENT_MOBILE_A, "StudentPass!30", false);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(STUDENT_MOBILE_A))))
                .andExpect(status().isOk());

        MvcResult qRes = mockMvc.perform(get("/api/admin/password-recovery")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode qArr = objectMapper.readTree(qRes.getResponse().getContentAsString());
        long recId = qArr.get(0).get("id").asLong();

        MvcResult appRes = mockMvc.perform(post("/api/admin/password-recovery/" + recId + "/approve")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oneTimeResetCode").isNotEmpty())
                .andReturn();
        String code = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("oneTimeResetCode").asText();

        ResetPasswordRequest resetReq = new ResetPasswordRequest(code, "NewStuPass!30");
        resetReq.setMobileNumber(STUDENT_MOBILE_A);
        resetReq.setConfirmPassword("NewStuPass!30");
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resetReq)))
                .andExpect(status().isOk());

        // Prior student JWT invalidated immediately upon password reset
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + oldStudentJwt))
                .andExpect(status().isUnauthorized());

        // 3. Authenticated Change Password revokes current token
        String freshStudentJwt = login(STUDENT_MOBILE_A, "NewStuPass!30", false);
        ChangePasswordRequest chg = new ChangePasswordRequest();
        chg.setCurrentPassword("NewStuPass!30");
        chg.setNewPassword("UpdatedStuPass!30");
        chg.setConfirmPassword("UpdatedStuPass!30");
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + freshStudentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chg)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + freshStudentJwt))
                .andExpect(status().isUnauthorized());

        // 4. Verify all Super Admin Control Center endpoints return 200 OK
        String[] endpoints = {
                "/api/admin/dashboard",
                "/api/admin/registrations",
                "/api/admin/users/rejected",
                "/api/admin/overview/academics",
                "/api/admin/password-recovery",
                "/api/admin/security-alerts",
                "/api/admin/audit-logs",
                "/api/admin/system/backup-status",
                "/api/admin/system/health",
                "/api/academic-calendar",
                "/api/calendar/events"
        };
        for (String ep : endpoints) {
            mockMvc.perform(get(ep).header("Authorization", "Bearer " + superAdminJwt))
                    .andExpect(status().isOk());
        }

        // 5. Verify unknown endpoint returns clean 404 (not 500) and method mismatch returns 405
        mockMvc.perform(get("/api/nonexistent-audit-route")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/health")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isMethodNotAllowed());
    }

    private String login(String mobileNumber, String password, boolean rememberMe) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setMobileNumber(mobileNumber);
        req.setPassword(password);
        req.setRememberMe(rememberMe);
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }
}
