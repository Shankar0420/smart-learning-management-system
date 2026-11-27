package com.lms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.LoginRequest;
import com.lms.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class AuthIntegrationTest {

    private static final AtomicLong MOBILE_SEQ = new AtomicLong(9250000001L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.seed.admin-password}")
    private String adminPassword;

    @Value("${app.seed.teacher-password}")
    private String teacherPassword;

    @Value("${app.seed.student-password}")
    private String studentPassword;

    @Test
    void testLoginSuperAdminSuccess() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9905340058");
        login.setPassword(adminPassword);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.mobileNumber").value("9905340058"))
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN"));
    }

    @Test
    void testLoginTeacherSuccess() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9123456780");
        login.setPassword(teacherPassword);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.mobileNumber").value("9123456780"))
                .andExpect(jsonPath("$.teacherId").value("9123456780"))
                .andExpect(jsonPath("$.role").value("TEACHER"));
    }

    @Test
    void testLoginStudentSuccess() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9876543210");
        login.setPassword(studentPassword);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.mobileNumber").value("9876543210"))
                .andExpect(jsonPath("$.studentId").value("9876543210"))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void testRegisterStudentWithOptionalEmailNullAndPendingApproval() throws Exception {
        String mobile = String.valueOf(MOBILE_SEQ.getAndIncrement());
        RegisterRequest register = new RegisterRequest();
        register.setName("Neha Student");
        register.setMobileNumber(mobile);
        register.setEmail(null);
        register.setPassword("pass12345");
        register.setConfirmPassword("pass12345");
        register.setDepartment("SCSE");
        register.setCourseName("B.Tech");
        register.setBranch("CSE");
        register.setSemester("3");
        register.setSection("A");
        register.setAcademicYear("2026-2027");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mobileNumber").value(mobile))
                .andExpect(jsonPath("$.studentId").value(mobile))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void testLoginInvalidCredentialsReturns401() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9905340058");
        login.setPassword("WrongPass!123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid mobile number or password"));
    }

    @Test
    void testDuplicateMobileNumberReturns409() throws Exception {
        RegisterRequest register = new RegisterRequest();
        register.setName("Duplicate Mobile Student");
        register.setMobileNumber("9876543210");
        register.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already registered")));
    }

    @Test
    void testInvalidMobileFormatReturns400() throws Exception {
        RegisterRequest register = new RegisterRequest();
        register.setName("Invalid Mobile User");
        register.setMobileNumber("12345");
        register.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGetCurrentUserWithValidJwtReturnsMobileAndProfile() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9876543210");
        login.setPassword(studentPassword);

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(response).get("token").asText();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mobileNumber").value("9876543210"))
                .andExpect(jsonPath("$.studentId").value("9876543210"))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void testProtectedEndpointWithoutJwtReturns401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }
}
