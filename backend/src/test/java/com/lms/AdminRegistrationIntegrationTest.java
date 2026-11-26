package com.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.AdminRegisterRequest;
import com.lms.dto.LoginRequest;
import com.lms.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class AdminRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Value("${app.seed.admin-password}")
    private String adminPassword;

    private String getSystemAdminToken() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setEmail("admin@lms.com");
        login.setPassword(adminPassword);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("token").asText();
    }

    @Test
    void testAnonymousUserCannotRegisterAdminThroughPublicRoute_Returns401() throws Exception {
        long timestamp = System.currentTimeMillis();
        AdminRegisterRequest req = new AdminRegisterRequest();
        req.setName("Intruder Admin");
        req.setEmail("intruder." + timestamp + "@lms.com");
        req.setPassword("Password123!");
        req.setConfirmPassword("Password123!");
        req.setRegistrationKey("ANY_ARBITRARY_KEY");

        mockMvc.perform(post("/api/auth/register-admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/admin/administrators")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testStudentAndTeacherCannotCreateAdmin_Returns403() throws Exception {
        String studentToken = jwtUtils.generateToken("student1@lms.com", "STUDENT");
        String teacherToken = jwtUtils.generateToken("teacher@lms.com", "TEACHER");

        AdminRegisterRequest req = new AdminRegisterRequest();
        req.setName("Unauthorized Admin");
        req.setEmail("unauth." + System.currentTimeMillis() + "@lms.com");
        req.setPassword("Password123!");
        req.setConfirmPassword("Password123!");

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/register-admin")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    void testPublicRegisterAdminEndpointIsDisabledEvenWithAdminToken_Returns403() throws Exception {
        String adminToken = getSystemAdminToken();

        AdminRegisterRequest req = new AdminRegisterRequest();
        req.setName("Direct Route Admin");
        req.setEmail("direct." + System.currentTimeMillis() + "@lms.com");
        req.setPassword("Password123!");
        req.setConfirmPassword("Password123!");

        mockMvc.perform(post("/api/auth/register-admin")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    void testAuthenticatedAdminCanCreateAnotherAdminAndNewlyCreatedAdminCanAccessDashboard() throws Exception {
        String adminToken = getSystemAdminToken();
        long timestamp = System.currentTimeMillis();
        String newAdminEmail = "dean." + timestamp + "@lms.com";
        String newAdminPass = "DeanSecurePass!2026";

        AdminRegisterRequest req = new AdminRegisterRequest();
        req.setName("Dr. Academic Dean");
        req.setEmail(newAdminEmail);
        req.setPassword(newAdminPass);
        req.setConfirmPassword(newAdminPass);

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Dr. Academic Dean"))
                .andExpect(jsonPath("$.email").value(newAdminEmail))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.password").doesNotExist());

        // Verify newly created admin logs in and accesses admin dashboard
        LoginRequest login = new LoginRequest();
        login.setEmail(newAdminEmail);
        login.setPassword(newAdminPass);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();

        String newAdminJwt = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + newAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").isNumber());

        // Verify appears in /api/admin/administrators
        mockMvc.perform(get("/api/admin/administrators")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem(newAdminEmail)));
    }

    @Test
    void testAdminCreation_ValidationAndConflictChecks() throws Exception {
        String adminToken = getSystemAdminToken();
        long ts = System.currentTimeMillis();

        // Mismatched passwords
        AdminRegisterRequest mismatch = new AdminRegisterRequest();
        mismatch.setName("Mismatch Admin");
        mismatch.setEmail("mismatch." + ts + "@lms.com");
        mismatch.setPassword("Password123!");
        mismatch.setConfirmPassword("Different123!");

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Passwords do not match")));

        // Duplicate email
        AdminRegisterRequest dup = new AdminRegisterRequest();
        dup.setName("Duplicate Admin");
        dup.setEmail("admin@lms.com");
        dup.setPassword("Password123!");
        dup.setConfirmPassword("Password123!");

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dup)))
                .andExpect(status().isConflict());

        // Short password
        AdminRegisterRequest shortPass = new AdminRegisterRequest();
        shortPass.setName("Short Pass Admin");
        shortPass.setEmail("short." + ts + "@lms.com");
        shortPass.setPassword("12345");
        shortPass.setConfirmPassword("12345");

        mockMvc.perform(post("/api/admin/administrators")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortPass)))
                .andExpect(status().isBadRequest());
    }
}
