package com.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.config.SecurityPropertiesValidator;
import com.lms.dto.ForgotPasswordRequest;
import com.lms.dto.LoginRequest;
import com.lms.dto.ResetPasswordRequest;
import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.repository.PasswordResetTokenRepository;
import com.lms.repository.RevokedTokenRepository;
import com.lms.repository.UserRepository;
import com.lms.security.JwtUtils;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class SecurityHardeningAndRevocationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Value("${app.seed.admin-password}")
    private String adminPassword;

    @Value("${app.jwt.secret}")
    private String configuredJwtSecret;

    @Value("${app.jwt.issuer}")
    private String configuredJwtIssuer;

    @Test
    void testSecurityPropertiesValidatorFailsFastOnMissingShortOrBannedSecrets() {
        SecurityPropertiesValidator validator = new SecurityPropertiesValidator();
        ReflectionTestUtils.setField(validator, "superAdminMobile", "9905340058");

        // Missing or null secret
        ReflectionTestUtils.setField(validator, "jwtSecret", null);
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        ReflectionTestUtils.setField(validator, "jwtSecret", "");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Whitespace-only secret
        ReflectionTestUtils.setField(validator, "jwtSecret", "                                        \t\n ");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Placeholder secrets from .env.example templates
        ReflectionTestUtils.setField(validator, "jwtSecret", "REPLACE_WITH_A_SECURE_RANDOM_SECRET");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        ReflectionTestUtils.setField(validator, "jwtSecret", "<replace-with-cryptographically-random-64-char-hex-secret>");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Short secret (< 32 bytes)
        ReflectionTestUtils.setField(validator, "jwtSecret", "short_secret_key");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Low-entropy repeated-character secret (>= 32 chars, weak entropy)
        ReflectionTestUtils.setField(validator, "jwtSecret", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Banned leaked default secret
        ReflectionTestUtils.setField(validator, "jwtSecret", "25bb53358f5b0802fc764175bf9a54e542f97cbc46581daab084cf439ca6f177");
        assertThrows(IllegalStateException.class, validator::validateSecurityConfiguration);

        // Valid strong 256-bit hex secret and Base64 secret (openssl rand -base64 32 format) succeed
        ReflectionTestUtils.setField(validator, "jwtSecret", "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        assertDoesNotThrow(validator::validateSecurityConfiguration);

        ReflectionTestUtils.setField(validator, "jwtSecret", "kJ8mP2vQ9xL4nR7wT1zB6cF3hM5yD8sA+eG0uV4iK9o=");
        assertDoesNotThrow(validator::validateSecurityConfiguration);
    }

    @Test
    void testPublicRegistrationCannotAssignAdminRoleEvenWithTamperedPayload() throws Exception {
        String mobile = "9240000101";
        String email = "escalate." + System.currentTimeMillis() + "@lms.com";
        Map<String, Object> tamperedPayload = Map.of(
                "name", "Privilege Escalation Attempt",
                "mobileNumber", mobile,
                "email", email,
                "password", "SecurePass123!",
                "role", "SUPER_ADMIN"
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tamperedPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.token").doesNotExist());

        User saved = userRepository.findByMobileNumber(mobile).orElseThrow();
        assertEquals(Role.STUDENT, saved.getRole());
        assertEquals(ApprovalStatus.PENDING, saved.getApprovalStatus());
        assertFalse(saved.isActive());
        assertNull(saved.getSuperAdminSingleton());
    }

    @Test
    void testJwtLogoutPersistsRevocationAndBlocksReuseAndRepeatedLogout() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String email = "revoke." + uid + "@lms.com";
        String rawPass = "RevokeTest!2026";
        User user = new User("Revoke Student " + uid, "9240000201", email, passwordEncoder.encode(rawPass), Role.STUDENT);
        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setActive(true);
        userRepository.save(user);

        // 1. Login to acquire live JWT
        LoginRequest login = new LoginRequest();
        login.setMobileNumber("9240000201");
        login.setPassword(rawPass);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        String jwt = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("token").asText();
        String jti = jwtUtils.getTokenIdFromToken(jwt);
        assertNotNull(jti);
        assertFalse(revokedTokenRepository.existsByTokenId(jti));

        // 2. Token works before logout
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mobileNumber").value("9240000201"));

        // 3. Logout revokes this exact token
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully"));

        assertTrue(revokedTokenRepository.existsByTokenId(jti), "Revoked JTI must be persisted in revoked_tokens");
        assertTrue(revokedTokenRepository.existsByTokenHash(JwtUtils.sha256Hex(jwt)), "SHA-256 hash must be persisted");

        // 4. Subsequent API access with revoked token MUST fail with 401
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());

        // 5. Repeated logout with revoked token MUST fail with 401
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testInvalidTamperedWrongKeyAndDeactivatedUserTokensRejected() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String mobile = "9240000301";
        String email = "deact." + uid + "@lms.com";
        User target = new User("Target User", mobile, email, passwordEncoder.encode("TargetPass!2026"), Role.STUDENT);
        target.setApprovalStatus(ApprovalStatus.APPROVED);
        target.setActive(true);
        target = userRepository.save(target);

        String validUserJwt = jwtUtils.generateToken("9240000301", "STUDENT", target.getTokenVersion());
        String adminJwt = jwtUtils.generateToken("9905340058", "SUPER_ADMIN");

        // 1. Malformed token rejected
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer malformed.jwt.token"))
                .andExpect(status().isUnauthorized());

        // 2. Wrong signing key rejected
        String rogueJwt = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer("galgotias-lms")
                .subject("9240000301")
                .claim("role", "STUDENT")
                .claim("tokenVersion", 1)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor("different_attacker_secret_key_must_be_long_enough_123".getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + rogueJwt))
                .andExpect(status().isUnauthorized());

        // 3. Deactivating user immediately invalidates existing active JWT
        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + validUserJwt))
                .andExpect(status().isUnauthorized());

        // 4. Primary Super Admin cannot be deactivated
        User primaryAdmin = userRepository.findByMobileNumber("9905340058").orElseThrow();
        mockMvc.perform(put("/api/admin/users/" + primaryAdmin.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void testPasswordResetInvalidatesPreviouslyIssuedJwt() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String mobile = "9240000401";
        String email = "pwreset." + uid + "@lms.com";
        User user = new User("Reset User", mobile, email, passwordEncoder.encode("OldPass!2026"), Role.STUDENT);
        user.setApprovalStatus(ApprovalStatus.APPROVED);
        user.setActive(true);
        user = userRepository.save(user);

        String preResetJwt = jwtUtils.generateToken(mobile, "STUDENT", user.getTokenVersion());
        String superAdminJwt = jwtUtils.generateToken("9905340058", "SUPER_ADMIN");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + preResetJwt))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(mobile))))
                .andExpect(status().isOk());

        MvcResult qRes = mockMvc.perform(get("/api/admin/password-recovery")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode qArr = objectMapper.readTree(qRes.getResponse().getContentAsString());
        long recId = -1;
        for (JsonNode n : qArr) {
            if (mobile.equals(n.path("mobileNumber").asText()) && "PENDING_VERIFICATION".equals(n.path("status").asText())) {
                recId = n.get("id").asLong();
                break;
            }
        }
        assertTrue(recId > 0);

        MvcResult appRes = mockMvc.perform(post("/api/admin/password-recovery/" + recId + "/approve")
                        .header("Authorization", "Bearer " + superAdminJwt))
                .andExpect(status().isOk())
                .andReturn();
        String resetToken = objectMapper.readTree(appRes.getResponse().getContentAsString())
                .get("oneTimeResetCode").asText();

        ResetPasswordRequest resetReq = new ResetPasswordRequest(resetToken, "BrandNewPass!2026");
        resetReq.setMobileNumber(mobile);
        resetReq.setConfirmPassword("BrandNewPass!2026");

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resetReq)))
                .andExpect(status().isOk());

        // Pre-reset JWT must now be rejected due to tokenVersion increment
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + preResetJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testExpiredJwtAndPendingUserTokensRejectedWith401() throws Exception {
        // 1. Forged/real-signed EXPIRED JWT (expired 60s ago) must be rejected with 401
        String expiredJwt = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(configuredJwtIssuer)
                .subject("9905340058")
                .claim("role", "ADMIN")
                .claim("tokenVersion", 1)
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(configuredJwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized());

        // 2. PENDING account holding a signed token must still be rejected with 401
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String mobile = "9240000501";
        User pendingUser = new User("Pending Stu", mobile, "pending." + uid + "@lms.com", passwordEncoder.encode("PendPass!2026"), Role.STUDENT);
        pendingUser.setApprovalStatus(ApprovalStatus.PENDING);
        pendingUser.setActive(false);
        pendingUser = userRepository.save(pendingUser);

        String pendingJwt = jwtUtils.generateToken(pendingUser.getMobileNumber(), "STUDENT", pendingUser.getTokenVersion());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + pendingJwt))
                .andExpect(status().isUnauthorized());
    }
}
