package com.lms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Direct JDBC Integration Verification using DriverManager, PreparedStatement,
 * ResultSet, try-with-resources, FK constraints, and transaction rollback.
 */
@SpringBootTest
public class JdbcSecurityVerificationTest {

    @Value("${spring.datasource.url}")
    private String jdbcUrl;

    @Value("${spring.datasource.username}")
    private String dbUsername;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    @Test
    void testDirectJdbcConnectivitySchemaRevokedTokensAndTransactionRollback() throws Exception {
        try (Connection conn = DriverManager.getConnection(jdbcUrl, dbUsername, dbPassword)) {
            assertNotNull(conn);
            assertFalse(conn.isClosed(), "Direct JDBC connection must be open");

            // 1. Verify schema tables exist via DatabaseMetaData
            DatabaseMetaData meta = conn.getMetaData();
            boolean hasUsers = false;
            boolean hasRevokedTokens = false;
            try (ResultSet tables = meta.getTables(null, null, null, new String[]{"TABLE"})) {
                while (tables.next()) {
                    String tableName = tables.getString("TABLE_NAME").toLowerCase();
                    if ("users".equals(tableName)) hasUsers = true;
                    if ("revoked_tokens".equals(tableName)) hasRevokedTokens = true;
                }
            }
            assertTrue(hasUsers, "users table must exist");
            assertTrue(hasRevokedTokens, "revoked_tokens table must exist");

            // 2. Verify seed Super Admin record via PreparedStatement (parameterized query)
            long existingAdminId = -1;
            String queryAdmin = "SELECT id, mobile_number, role, active FROM users WHERE mobile_number = ?";
            try (PreparedStatement ps = conn.prepareStatement(queryAdmin)) {
                ps.setString(1, "9905340058");
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next(), "Seeded Super Admin row should exist in test database");
                    existingAdminId = rs.getLong("id");
                    assertEquals("SUPER_ADMIN", rs.getString("role"));
                    assertTrue(rs.getBoolean("active"));
                }
            }

            // 3. Verify transaction rollback cleanly reverts uncommitted changes
            String tokenId = "jdbc-rollback-" + UUID.randomUUID();
            String tokenHash = "hash-" + UUID.randomUUID().toString().replace("-", "");
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            Timestamp exp = Timestamp.valueOf(LocalDateTime.now().plusHours(1));

            conn.setAutoCommit(false);
            String insertRevokedSql = "INSERT INTO revoked_tokens (token_id, token_hash, user_id, expires_at, revoked_at, created_at) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ins = conn.prepareStatement(insertRevokedSql)) {
                ins.setString(1, tokenId);
                ins.setString(2, tokenHash);
                ins.setLong(3, existingAdminId);
                ins.setTimestamp(4, exp);
                ins.setTimestamp(5, now);
                ins.setTimestamp(6, now);
                int rows = ins.executeUpdate();
                assertEquals(1, rows);
            }

            conn.rollback();
            conn.setAutoCommit(true);

            // Confirm rolled-back row is NOT persisted
            try (PreparedStatement check = conn.prepareStatement("SELECT COUNT(*) FROM revoked_tokens WHERE token_id = ?")) {
                check.setString(1, tokenId);
                try (ResultSet rs = check.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(0, rs.getInt(1), "Rolled-back insert must not remain in database");
                }
            }

            // 4. Commit a valid revoked token entry, verify read via ResultSet, then clean up inside transaction
            String committedJti = "jdbc-commit-" + UUID.randomUUID();
            String committedHash = "chash-" + UUID.randomUUID().toString().replace("-", "");
            conn.setAutoCommit(false);
            try (PreparedStatement ins = conn.prepareStatement(insertRevokedSql)) {
                ins.setString(1, committedJti);
                ins.setString(2, committedHash);
                ins.setLong(3, existingAdminId);
                ins.setTimestamp(4, exp);
                ins.setTimestamp(5, now);
                ins.setTimestamp(6, now);
                ins.executeUpdate();
            }
            conn.commit();
            conn.setAutoCommit(true);

            try (PreparedStatement verify = conn.prepareStatement("SELECT token_hash, user_id FROM revoked_tokens WHERE token_id = ?")) {
                verify.setString(1, committedJti);
                try (ResultSet rs = verify.executeQuery()) {
                    assertTrue(rs.next(), "Committed revoked token must persist");
                    assertEquals(committedHash, rs.getString("token_hash"));
                    assertEquals(existingAdminId, rs.getLong("user_id"));
                }
            }

            // Clean up test row
            try (PreparedStatement del = conn.prepareStatement("DELETE FROM revoked_tokens WHERE token_id = ?")) {
                del.setString(1, committedJti);
                assertEquals(1, del.executeUpdate());
            }
        }
    }
}
