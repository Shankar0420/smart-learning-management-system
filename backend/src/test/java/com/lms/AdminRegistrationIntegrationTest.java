package com.lms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.LoginRequest;
import com.lms.dto.SuperAdminSetupRequest;
import com.lms.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

    @Test
    void testSuperAdminStatusReportsInitializedAndSetupRemainsPermanentlyLocked() throws Exception {
        mockMvc.perform(get("/api/auth/super-admin/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.initialized").value(true));

        SuperAdminSetupRequest duplicateReq = new SuperAdminSetupRequest();
        duplicateReq.setName("Second Super Admin");
        duplicateReq.setMobileNumber("9905340058");
        duplicateReq.setPassword("StrongPass!2026");
        duplicateReq.setConfirmPassword("StrongPass!2026");

        mockMvc.perform(post("/api/auth/super-admin/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already initialized")));
    }

    @Test
    void testUnauthorizedMobileCannotBypassSuperAdminSetupLock() throws Exception {
        SuperAdminSetupRequest req = new SuperAdminSetupRequest();
        req.setName("Unauthorized Setup Attempt");
        req.setMobileNumber("9111111111");
        req.setPassword("StrongPass!2026");
        req.setConfirmPassword("StrongPass!2026");

        mockMvc.perform(post("/api/auth/super-admin/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void testLegacyPublicRegisterAdminEndpointIsRemovedAndBlocked() throws Exception {
        String studentToken = jwtUtils.generateToken("9876543210", "STUDENT");

        mockMvc.perform(post("/api/auth/register-admin")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked\",\"mobileNumber\":\"9111122222\",\"password\":\"AdminPass!2026\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testStudentAndTeacherCannotAccessAdministratorsDirectory() throws Exception {
        String studentToken = jwtUtils.generateToken("9876543210", "STUDENT");
        String teacherToken = jwtUtils.generateToken("9123456780", "TEACHER");

        mockMvc.perform(get("/api/admin/administrators")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/administrators")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void testSuperAdminCanViewExclusiveSuperAdministratorAndCannotBeDeactivated() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9905340058");
        login.setPassword(adminPassword);

        String loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN"))
                .andReturn().getResponse().getContentAsString();

        String superAdminToken = objectMapper.readTree(loginRes).get("token").asText();
        long superAdminId = objectMapper.readTree(loginRes).get("id").asLong();

        mockMvc.perform(get("/api/admin/administrators")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[*].mobileNumber", hasItem("9905340058")))
                .andExpect(jsonPath("$[0].role").value("SUPER_ADMIN"));

        mockMvc.perform(put("/api/admin/users/" + superAdminId + "/deactivate")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("Protected Super Administrator")));
    }
}
