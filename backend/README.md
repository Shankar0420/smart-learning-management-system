# Galgotias LMS — Backend Service

Spring Boot 3.2.5 / Java 17 REST API powering authentication, academic workflows, faculty document vaults, assessments, analytics, and persistent JWT revocation.

---

## Tech Stack & Module Breakdown

- **Runtime**: Java 17, Spring Boot `3.2.5`, Spring Web, Spring Data JPA (Hibernate `6.4.4.Final`), Spring Security, Bean Validation
- **Auth**: `io.jsonwebtoken:jjwt` `0.12.5` (HS256 signed JWTs + DB-backed revocation in `revoked_tokens`)
- **Database Drivers**: MariaDB Connector/J (`runtime`) and H2 (`test`)
- **Codebase Footprint**:
  - `23` REST Controllers (`com.lms.controller`)
  - `26` Service classes (`com.lms.service`)
  - `28` JPA Repositories (`com.lms.repository`)
  - `32` Entities & Enums (`com.lms.entity` — 28 relational tables + 4 enums)
  - `57` DTOs (`com.lms.dto`)
  - `6` Security classes (`com.lms.security`)

---

## Configuration & Startup Fail-Fast Validation

Configuration templates live at:
- `backend/.env.example`
- `backend/src/main/resources/application.properties.example`

`SecurityPropertiesValidator` implements `BeanFactoryPostProcessor`, `EnvironmentAware`, and `PriorityOrdered` (`Ordered.HIGHEST_PRECEDENCE`). It validates `app.jwt.secret` (`${JWT_SECRET:}` / `${JWT_SECRET}`) **before** HikariCP, Hibernate `EntityManagerFactory`, or embedded Tomcat initialize:
- Rejects missing, empty, or whitespace-only `JWT_SECRET`
- Enforces `>= 32` UTF-8 bytes (256 bits) and minimum character entropy for HS256 signing
- Rejects placeholder strings (such as `REPLACE_WITH_A_SECURE_RANDOM_SECRET` or `<...>`) and known weak/default secrets without logging secret values

### Aiven Cloud & Local MariaDB Support

`AivenSslInitializer` (`EnvironmentPostProcessor` & `ApplicationContextInitializer`) extracts `classpath:/aiven-ca.pem` onto the filesystem and rewrites `serverSslCert=classpath...` references in `spring.datasource.url` so MariaDB Connector/J works cleanly from executable JARs.

---

## Database Schema & Migrations

Non-destructive incremental migrations are located in `backend/database/migrations/`:

| Migration | Purpose |
| --- | --- |
| `V2__phase2_professional_ids_and_token_revocation.sql` | Professional/employee ID sequences & `token_version` user column |
| `V3__phase3_study_materials_and_features.sql` | Study materials, bookmarks, and core phase-3 tables |
| `V4__university_platform_enhancement.sql` | Announcements, audit logs, certificates, and university workflows |
| `V5__complete_university_feature_upgrade.sql` | Attendance sessions/records, faculty documents, calendar events, quizzes |
| `V6__jwt_revocation_and_security_hardening.sql` | Creates `revoked_tokens` (`token_id`, `token_hash`, `user_id` FK -> `users.id`) |
| `V7__quiz_attempt_unique_constraint.sql` | Adds `UNIQUE KEY uk_quiz_student (quiz_id, student_id)` on `quiz_attempts` |

Hibernate schema alignment note:
- `AttendanceRecord.status` carries `@JdbcTypeCode(SqlTypes.VARCHAR)` alongside `@Enumerated(EnumType.STRING)` and `@Column(length = 20)` so Hibernate 6 `ddl-auto=validate` matches the existing `varchar(20)` column in `lms_db` (while `users.role`, `users.approval_status`, and `enrollments.status` remain native `ENUM` columns).

---

## Running & Building

From the repository root (or inside `backend/` omitting `-f backend/pom.xml`):

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export JWT_SECRET="$(openssl rand -base64 32)"
export DB_URL="jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME="root"
export DB_PASSWORD=""

# Development run (or use ../start-backend.sh to auto-load a gitignored .env)
mvn -f backend/pom.xml spring-boot:run

# Production-strict schema validation run using packaged JAR
mvn -f backend/pom.xml clean package
HIBERNATE_DDL_AUTO=validate java -jar backend/target/lms-backend-1.0.0.jar
```

*(In sandboxed/offline environments, pass `-o -Daether.syncContext.named.factory=noop` to `mvn`.)*

---

## Testing & Direct JDBC Verification

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17 mvn -f backend/pom.xml test
```

- **15 JUnit 5 / Spring MockMvc suites** (`79` test cases) covering auth, expired JWT rejection, registration approval, JWT revocation, password reset invalidation, IDOR/ownership boundaries, quiz schedule/concurrency/negative marking, assignment grading locks/deadlines, MIME/payload/path traversal blocking, Aiven SSL initialization, and H2 direct JDBC rollback (`JdbcSecurityVerificationTest`).
- **Live MariaDB Direct JDBC Verifier**: `com.lms.MariaDbDirectJdbcVerifier` connects directly to `lms_db` via `DriverManager` to verify existing user integrity, transactional rollback on `revoked_tokens`, and foreign-key enforcement (`fk_revoked_token_user`).
