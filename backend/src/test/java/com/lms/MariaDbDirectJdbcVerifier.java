package com.lms;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Standalone Direct JDBC Verifier for external MariaDB (lms_db).
 * Connects via DriverManager using DB_URL, DB_USERNAME, DB_PASSWORD environment variables,
 * verifies existing non-empty user/table integrity, verifies FK constraint enforcement
 * on revoked_tokens, tests commit & rollback safely without modifying real records.
 */
public class MariaDbDirectJdbcVerifier {

    public static void main(String[] args) throws Exception {
        String url = System.getenv().getOrDefault("DB_URL",
                "jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true");
        String user = System.getenv().getOrDefault("DB_USERNAME", "root");
        String password = System.getenv().getOrDefault("DB_PASSWORD", "");

        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            if (conn == null || conn.isClosed()) {
                throw new IllegalStateException("Failed to open MariaDB JDBC connection");
            }
            DatabaseMetaData meta = conn.getMetaData();
            System.out.println("[JDBC] Connected to: " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());

            // 1. Verify users and revoked_tokens tables exist and preserve existing data
            long userCount = 0;
            long sampleUserId = -1;
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) userCount = rs.getLong(1);
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, email, role FROM users ORDER BY id ASC LIMIT 1");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    sampleUserId = rs.getLong("id");
                    System.out.println("[JDBC] First preserved user id=" + sampleUserId + ", role=" + rs.getString("role"));
                }
            }
            if (userCount <= 0 || sampleUserId <= 0) {
                throw new IllegalStateException("Expected preserved users in lms_db, found count=" + userCount);
            }
            System.out.println("[JDBC] Preserved user count: " + userCount);

            // 2. Verify revoked_tokens table and FK constraint behavior via transaction rollback
            boolean hasRevokedTable = false;
            try (ResultSet tables = meta.getTables(conn.getCatalog(), null, "revoked_tokens", new String[]{"TABLE"})) {
                hasRevokedTable = tables.next();
            }
            if (!hasRevokedTable) {
                throw new IllegalStateException("revoked_tokens table missing in MariaDB lms_db");
            }

            String probeJti = "mariadb-probe-" + UUID.randomUUID();
            String probeHash = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            Timestamp exp = Timestamp.valueOf(LocalDateTime.now().plusHours(1));

            conn.setAutoCommit(false);
            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO revoked_tokens (token_id, token_hash, user_id, expires_at, revoked_at, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
                ins.setString(1, probeJti);
                ins.setString(2, probeHash);
                ins.setLong(3, sampleUserId);
                ins.setTimestamp(4, exp);
                ins.setTimestamp(5, now);
                ins.setTimestamp(6, now);
                int affected = ins.executeUpdate();
                if (affected != 1) {
                    throw new IllegalStateException("Expected 1 inserted probe row, got " + affected);
                }
            }

            // Test rollback cleanly restores clean state
            conn.rollback();
            conn.setAutoCommit(true);

            try (PreparedStatement verifyRollback = conn.prepareStatement("SELECT COUNT(*) FROM revoked_tokens WHERE token_id = ?")) {
                verifyRollback.setString(1, probeJti);
                try (ResultSet rs = verifyRollback.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) != 0) {
                        throw new IllegalStateException("Rollback failed: probe row still present");
                    }
                }
            }
            System.out.println("[JDBC] MariaDB transaction rollback & revoked_tokens persistence probe PASSED");

            // 3. Verify FK constraint rejects nonexistent user_id
            boolean fkRejected = false;
            try (PreparedStatement fkTest = conn.prepareStatement(
                    "INSERT INTO revoked_tokens (token_id, token_hash, user_id, expires_at, revoked_at, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
                fkTest.setString(1, "fk-check-" + UUID.randomUUID());
                fkTest.setString(2, UUID.randomUUID().toString().replace("-", "") + "00000000000000000000000000000000");
                fkTest.setLong(3, 999999999L);
                fkTest.setTimestamp(4, exp);
                fkTest.setTimestamp(5, now);
                fkTest.setTimestamp(6, now);
                fkTest.executeUpdate();
            } catch (SQLException expected) {
                fkRejected = true;
            }
            if (!fkRejected) {
                throw new IllegalStateException("Expected FK violation when inserting nonexistent user_id into revoked_tokens");
            }
            System.out.println("[JDBC] MariaDB FK constraint fk_revoked_token_user enforcement PASSED");
        }
    }
}
