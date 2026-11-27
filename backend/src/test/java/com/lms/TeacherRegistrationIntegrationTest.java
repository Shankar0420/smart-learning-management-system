package com.lms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.LoginRequest;
import com.lms.dto.TeacherRegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class TeacherRegistrationIntegrationTest {

    private static final AtomicLong MOBILE_SEQ = new AtomicLong(9260000001L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.seed.admin-password}")
    private String adminPassword;

    private String loginAsSuperAdmin() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9905340058");
        login.setPassword(adminPassword);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void testTeacherRegistrationIsPendingAndBlockedUntilSuperAdminApproval() throws Exception {
        long ts = System.currentTimeMillis();
        String mobile = String.valueOf(MOBILE_SEQ.getAndIncrement());
        String teacherEmail = "prof.pending." + ts + "@galgotias.edu";

        TeacherRegisterRequest req = new TeacherRegisterRequest();
        req.setName("Prof. Pending Faculty");
        req.setMobileNumber(mobile);
        req.setEmail(teacherEmail);
        req.setDepartment("SCSE");
        req.setDesignation("Assistant Professor");
        req.setPassword("pass12345");
        req.setConfirmPassword("pass12345");

        MvcResult regRes = mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mobileNumber").value(mobile))
                .andExpect(jsonPath("$.teacherId").value(mobile))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andReturn();

        long teacherId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

        // Pending teacher login must fail
        LoginRequest pendingLogin = new LoginRequest();
        pendingLogin.setMobileNumber(mobile);
        pendingLogin.setPassword("pass12345");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pendingLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("pending approval")));

        String adminToken = loginAsSuperAdmin();

        // Appears in pending teachers queue
        mockMvc.perform(get("/api/admin/teachers/pending")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].mobileNumber", hasItem(mobile)));

        // Super Admin approves teacher
        mockMvc.perform(put("/api/admin/teachers/" + teacherId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.teacherId").value(mobile))
                .andExpect(jsonPath("$.professionalId").value(mobile));

        // Login succeeds after approval
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pendingLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.teacherId").value(mobile))
                .andExpect(jsonPath("$.role").value("TEACHER"));
    }

    @Test
    void testTeacherRegistrationSupportsNullableEmailAndRejectsDuplicateMobile() throws Exception {
        String mobile = String.valueOf(MOBILE_SEQ.getAndIncrement());
        TeacherRegisterRequest req1 = new TeacherRegisterRequest();
        req1.setName("Teacher No Email");
        req1.setMobileNumber(mobile);
        req1.setEmail(null);
        req1.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mobileNumber").value(mobile));

        TeacherRegisterRequest req2 = new TeacherRegisterRequest();
        req2.setName("Teacher Dup Mobile");
        req2.setMobileNumber(mobile);
        req2.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already registered")));
    }

    @Test
    void testDuplicateEmailReturns409() throws Exception {
        long timestamp = System.currentTimeMillis();
        TeacherRegisterRequest req1 = new TeacherRegisterRequest();
        req1.setName("Teacher One");
        req1.setMobileNumber(String.valueOf(MOBILE_SEQ.getAndIncrement()));
        req1.setEmail("dup." + timestamp + "@galgotias.edu");
        req1.setEmployeeId("EMP1-" + timestamp);
        req1.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        // Same non-null email, different mobile & empId
        TeacherRegisterRequest req2 = new TeacherRegisterRequest();
        req2.setName("Teacher Two");
        req2.setMobileNumber(String.valueOf(MOBILE_SEQ.getAndIncrement()));
        req2.setEmail("dup." + timestamp + "@galgotias.edu");
        req2.setEmployeeId("EMP2-" + timestamp);
        req2.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Email is already registered")));
    }

    @Test
    void testDuplicateEmployeeIdReturns409() throws Exception {
        long timestamp = System.currentTimeMillis();
        TeacherRegisterRequest req1 = new TeacherRegisterRequest();
        req1.setName("Teacher Alpha");
        req1.setMobileNumber(String.valueOf(MOBILE_SEQ.getAndIncrement()));
        req1.setEmail("alpha." + timestamp + "@galgotias.edu");
        req1.setEmployeeId("EMP-SAME-" + timestamp);
        req1.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        // Different email & mobile, same empId
        TeacherRegisterRequest req2 = new TeacherRegisterRequest();
        req2.setName("Teacher Beta");
        req2.setMobileNumber(String.valueOf(MOBILE_SEQ.getAndIncrement()));
        req2.setEmail("beta." + timestamp + "@galgotias.edu");
        req2.setEmployeeId("EMP-SAME-" + timestamp);
        req2.setPassword("pass12345");

        mockMvc.perform(post("/api/auth/register-teacher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Employee ID is already registered")));
    }

    @Test
    void testNonAdminCannotApproveTeacher() throws Exception {
        mockMvc.perform(put("/api/admin/teachers/1/approve"))
                .andExpect(status().isUnauthorized());
    }
}
