# Direct JDBC Verification Report — Galgotias LMS

## 1. Objective

Verify database schema integrity, parameterized JDBC connectivity (`DriverManager`, `PreparedStatement`, `ResultSet`, `DatabaseMetaData`), transactional rollback/commit behavior, and foreign-key constraint enforcement on `revoked_tokens` both inside the automated test suite and against the live local **MariaDB `lms_db`** instance—while strictly preserving every existing record.

---

## 2. Automated H2 JDBC Verification (`JdbcSecurityVerificationTest`)

Source: [`JdbcSecurityVerificationTest.java`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/test/java/com/lms/JdbcSecurityVerificationTest.java)

- **Driver / URL**: Injected `${spring.datasource.url}` (`jdbc:h2:mem:lms_test_db` during test runs).
- **Checks Performed**:
  1. Verified `users` and `revoked_tokens` tables exist via `Connection.getMetaData().getTables(...)`.
  2. Verified seeded admin record via parameterized `PreparedStatement` (`SELECT id, email, role, active FROM users WHERE email = ?`).
  3. Tested transaction rollback: disabled auto-commit (`conn.setAutoCommit(false)`), inserted a unique probe row into `revoked_tokens`, executed `conn.rollback()`, and asserted `SELECT COUNT(*) ... = 0`.
  4. Tested transaction commit & cleanup: committed a transient probe row, verified persisted `token_hash` and `user_id` via `ResultSet`, and removed the test probe row.
- **Outcome**: Passed (`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`).

---

## 3. Live MariaDB `lms_db` Direct JDBC Probe (`MariaDbDirectJdbcVerifier`)

Source: [`MariaDbDirectJdbcVerifier.java`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/test/java/com/lms/MariaDbDirectJdbcVerifier.java)

- **Connection Target**: `jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true` (`MySQL 26.7.0` wire protocol reported by MariaDB).
- **Verified Live Output**:
  - `Connected to: MySQL 26.7.0`
  - `First preserved user id=1, role=ADMIN`
  - `Preserved user count: 39`
  - `MariaDB transaction rollback & revoked_tokens persistence probe PASSED`
  - `Error: 1452-23000: Cannot add or update a child row: a foreign key constraint fails (\`lms_db\`.\`revoked_tokens\`, CONSTRAINT \`fk_revoked_token_user\` FOREIGN KEY (\`user_id\`) REFERENCES \`users\` (\`id\`) ON DELETE CASCADE)`
  - `MariaDB FK constraint fk_revoked_token_user enforcement PASSED`

---

## 4. Schema Integrity & Data Preservation Summary

Applied migrations:
- [`V6__jwt_revocation_and_security_hardening.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/migrations/V6__jwt_revocation_and_security_hardening.sql)
- [`V7__quiz_attempt_unique_constraint.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/migrations/V7__quiz_attempt_unique_constraint.sql)

| Check | Verified Value |
| --- | --- |
| Total tables in `lms_db` | `28` |
| `revoked_tokens` table & FK `fk_revoked_token_user` | Present and enforced |
| `quiz_attempts` `uk_quiz_student (quiz_id, student_id)` | Present and enforced |
| Pre-existing `users` preserved (`ADMIN`) | `14` |
| Pre-existing `users` preserved (`TEACHER`) | `18` |
| Pre-existing `users` preserved (`STUDENT`) | `7` |
| **Total preserved `users`** | **`39`** |
| **Preserved `courses` / `assignment_submissions` / `quiz_attempts`** | **`8` / `4` / `4`** |
