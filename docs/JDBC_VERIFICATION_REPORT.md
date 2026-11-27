# Direct JDBC Verification Report — Galgotias LMS

## 1. Objective

Verify database schema integrity, parameterized JDBC connectivity (`DriverManager`, `PreparedStatement`, `ResultSet`, `DatabaseMetaData`), transactional rollback/commit behavior, and foreign-key constraint enforcement on `revoked_tokens` both inside the automated test suite and against the live local **MariaDB `lms_db`** instance—while strictly preserving every existing record.

---

## 2. Automated H2 JDBC Verification (`JdbcSecurityVerificationTest`)

Source: [`JdbcSecurityVerificationTest.java`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/test/java/com/lms/JdbcSecurityVerificationTest.java)

- **Driver / URL**: Injected `${spring.datasource.url}` (`jdbc:h2:mem:lms_test_db` during test runs).
- **Checks Performed**:
  1. Verified `users` and `revoked_tokens` tables exist via `Connection.getMetaData().getTables(...)`.
  2. Verified seeded `SUPER_ADMIN` record via parameterized `PreparedStatement` (`SELECT id, mobile_number, role, active FROM users WHERE mobile_number = ?`, `"9905340058"` -> `role = SUPER_ADMIN`).
  3. Tested transaction rollback: disabled auto-commit (`conn.setAutoCommit(false)`), inserted a unique probe row into `revoked_tokens`, executed `conn.rollback()`, and asserted `SELECT COUNT(*) ... = 0`.
  4. Tested transaction commit & cleanup: committed a transient probe row, verified persisted `token_hash` and `user_id` via `ResultSet`, and removed the test probe row.
- **Outcome**: Passed (`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`).

---

## 3. Live MariaDB `lms_db` & LMS 3.0 Post-Reset Schema Verification

Executed on `2026-11-27` against MariaDB `26.7.0` (`127.0.0.1:3306`) after applying [`V8__lms_3_0_mobile_auth_and_super_admin.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/migrations/V8__lms_3_0_mobile_auth_and_super_admin.sql) and running the approved reset ([`reset_lms_3_0.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/reset_lms_3_0.sql)):

- **Packaged JAR Strict Schema Boot (`HIBERNATE_DDL_AUTO=validate` against `lms_db`)**:
  - `LmsApplication` started cleanly without schema validation errors.
  - `GET /api/health` -> `200 UP`; `GET /api/auth/super-admin/status` -> `{"initialized": false}`.
- **Disposable Clone (`lms_db_e2e_verify`) SQL Engine & Persistence Checks**:
  - Verified MariaDB rejects duplicate `mobile_number` and second `super_admin_singleton = 1` at the SQL engine constraint layer.
  - Verified full JVM shutdown + restart preserves created `SUPER_ADMIN`, approved Student/Teacher, updated password, and persistent `revoked_tokens` blocks (`401`), then cleanly dropped `lms_db_e2e_verify`.
- **Exact Live `lms_db` Table & Constraint Counts (`SELECT COUNT(*)` across all 28 tables)**:
  - Total tables: `28`; Foreign key constraints: `42`; `@@FOREIGN_KEY_CHECKS = 1`.
  - `users` schema verified: `mobile_number varchar(10) NOT NULL UNI`, `super_admin_singleton int NULL UNI`, `role enum('SUPER_ADMIN','ADMIN','TEACHER','STUDENT') NOT NULL`, `email varchar(255) NULL UNI`.
  - All `27` data/user tables = **`0` exact rows** (`users = 0`, ready for manual one-time Super Admin setup at `/pages/register-admin.html`).
  - `id_sequences` = **`2` rows** (`STU_2026 = 0`, `TEA_2026 = 0`).
  - *(Note: `MariaDbDirectJdbcVerifier` targets a populated `users` table and was not run directly against empty post-reset `lms_db`; direct MariaDB SQL + JAR `validate` + `JdbcSecurityVerificationTest` cover the post-reset database layer.)*
