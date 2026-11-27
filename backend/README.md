# Galgotias LMS 3.0 — Backend Service

Spring Boot 3.2.5 / Java 17 REST API powering 10-digit mobile authentication, exclusive protected Super Administrator governance, registration approval workflows, 20-module Control Center APIs, faculty vaults, assessments, analytics, and persistent JWT revocation.

---

## Tech Stack & Module Breakdown

- **Runtime**: Java 17, Spring Boot `3.2.5`, Spring Web, Spring Data JPA (Hibernate `6.4.4.Final`), Spring Security, Bean Validation
- **Auth**: `io.jsonwebtoken:jjwt` `0.12.5` (HS256 signed JWTs with `sub=mobileNumber`, `jti`, `iss`, `tokenVersion`, `rememberMe` TTL, plus DB revocation in `revoked_tokens`)
- **Database Drivers**: MariaDB Connector/J (`runtime`) and H2 (`test`)
- **Codebase Footprint (`190` main Java files)**:
  - `23` REST Controllers (`com.lms.controller`)
  - `28` Service classes (`com.lms.service`) including `AdminControlCenterService`, `LoginAttemptMonitorService`, `PasswordResetService`, `UserService`, `AuthService`
  - `28` JPA Repositories (`com.lms.repository`)
  - `32` Entities & Enums (`com.lms.entity` — `28` tables + `4` enums including `Role.SUPER_ADMIN`)
  - `61` DTOs (`com.lms.dto`)
  - `6` Security classes (`com.lms.security`)
  - `4` Configuration classes (`com.lms.config`) including `SecurityPropertiesValidator` & `SuperAdminBootstrapRunner`
  - `6` Exception classes (`com.lms.exception`), `1` `MobileNumberUtils` (`com.lms.util`), `1` `LmsApplication`

---

## Startup Security & Super Admin Bootstrap

1. [`SecurityPropertiesValidator`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/config/SecurityPropertiesValidator.java) (`BeanFactoryPostProcessor`, `Ordered.HIGHEST_PRECEDENCE`) validates `JWT_SECRET`, `SUPER_ADMIN_MOBILE` (`app.super-admin.mobile`, 10-digit validation), and any supplied `SUPER_ADMIN_INITIAL_PASSWORD` (`>= 8` chars) **before** HikariCP or Hibernate initialize.
2. [`SuperAdminBootstrapRunner`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/config/SuperAdminBootstrapRunner.java) provisions the `SUPER_ADMIN` only if zero `SUPER_ADMIN` accounts exist **and** `SUPER_ADMIN_INITIAL_PASSWORD` is explicitly configured; otherwise it logs that manual one-time setup via `/pages/register-admin.html` is active.
3. [`AivenSslInitializer`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/config/AivenSslInitializer.java) normalizes `classpath:/aiven-ca.pem` for packaged JAR execution against SSL-enabled MariaDB instances.

---

## Database Schema, Migrations & Reset Scripts

Incremental SQL migrations live in [`backend/database/migrations/`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/migrations/):

| Artifact | Purpose |
| --- | --- |
| `V2` – `V5` | Core academic tables, professional ID sequence table (`id_sequences`), attendance, faculty docs, calendar, quizzes |
| `V6__jwt_revocation_and_security_hardening.sql` | Creates `revoked_tokens` (`token_id`, `token_hash`, `fk_revoked_token_user`) |
| `V7__quiz_attempt_unique_constraint.sql` | Adds `UNIQUE KEY uk_quiz_student (quiz_id, student_id)` on `quiz_attempts` |
| `V8__lms_3_0_mobile_auth_and_super_admin.sql` | Extends `users.role` to `ENUM('SUPER_ADMIN','ADMIN','TEACHER','STUDENT')`, makes `users.email` nullable, enforces `mobile_number VARCHAR(10) NOT NULL UNIQUE` & `super_admin_singleton INT NULL UNIQUE`, adds student academic columns, approval audit columns, manual recovery fields on `password_reset_tokens` (`token_hash`, `status`, `requested_ip`, `approved_by`, `rejection_reason`), and `audit_logs.actor_mobile` |
| `reset_lms_3_0_dry_run.sql` / `reset_lms_3_0.sql` | FK-ordered transactional reset scripts (already executed cleanly against live `lms_db` with backups stored in gitignored `backups/`) |

---

## Running & Packaging

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export JWT_SECRET="$(openssl rand -base64 32)"
export DB_URL="jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME="root"
export DB_PASSWORD=""
export SUPER_ADMIN_MOBILE="9905340058"

# Development launch (or ../start-backend.sh)
mvn -f backend/pom.xml spring-boot:run

# Run all 16 JUnit test suites (84 tests) & package executable JAR
mvn -f backend/pom.xml clean test package

# Strict Hibernate 6 schema validation launch
HIBERNATE_DDL_AUTO=validate java -jar backend/target/lms-backend-1.0.0.jar
```

*(In offline/sandboxed environments, add `-o -Daether.syncContext.named.factory=noop` to `mvn`.)*

---

## Testing Verification

- **JUnit 5 / Spring MockMvc / H2 Suite**: `16` test classes, **`84` tests passing (`0` failures, `0` errors, `0` skipped)** — including [`Lms30MobileAndSuperAdminAcceptanceTest`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/test/java/com/lms/Lms30MobileAndSuperAdminAcceptanceTest.java) validating zero-user initial state, unauthorized mobile rejection, concurrent 2-thread setup lock, nullable email support, approval/rejection workflows, failed-login alerting, manual password recovery, and Control Center endpoints.
- **Test Upload Isolation**: [`backend/src/test/resources/application.properties`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/test/resources/application.properties) routes test uploads to `${java.io.tmpdir}/lms-test-uploads`, keeping `backend/uploads/` clean.
- **Live MariaDB Direct JDBC & E2E**: Verified directly against MariaDB `26.7.0` (`lms_db` and disposable `lms_db_e2e_verify` clone) including restart persistence, SQL `UNIQUE` constraints (`mobile_number`, `super_admin_singleton`), `HIBERNATE_DDL_AUTO=validate`, and `0`-user post-reset readiness.
