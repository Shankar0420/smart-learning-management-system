# Galgotias LMS — Smart Learning Management System

A university-grade **Learning Management System (LMS)** built with **Java 17**, **Spring Boot 3.2.5**, **Spring Security (Stateless JWT + Persistent Token Revocation)**, **MariaDB**, and a **multi-page HTML5 / CSS3 / Vanilla JavaScript + Vite** frontend.

---

## Key Features

- **Role-Based Access Control (`ADMIN`, `TEACHER`, `STUDENT`)** with method-level authorization (`@PreAuthorize`) and resource-ownership validation across courses, modules, lessons, attendance, grades, assignments, quizzes, study materials, and faculty documents.
- **Hardened JWT Authentication & Server-Side Revocation**:
  - JJWT `0.12.5` HS256 tokens signed with an environment-supplied secret (`JWT_SECRET`, minimum 32 bytes), including unique `jti`, `iss`, and `tokenVersion` claims.
  - Persistent `revoked_tokens` table storing revoked token IDs and SHA-256 token digests on `POST /api/auth/logout`.
  - Immediate token invalidation via `tokenVersion` increments on password reset, user deactivation, and rejection.
  - Pre-JPA fail-fast startup guard (`SecurityPropertiesValidator`) that aborts before database pool or Hibernate initialization if `JWT_SECRET` is missing, shorter than 32 bytes, or set to a weak/placeholder value.
  - Privileged administrator provisioning restricted exclusively to authenticated `ADMIN` users via `POST /api/admin/administrators`.
- **Academic & Assessment Modules**:
  - Course catalog, syllabus modules, sequential lessons, lesson progress tracking, and verified PDF-style course completion certificates (`progressPercentage >= 100` & `totalLessons > 0`).
  - Timed/scheduled quizzes (`QuizService`) with server-side grading, optional negative marking, single-attempt enforcement (`409 Conflict` on duplicates), answer-hiding for students, and option-to-question ownership checks.
  - Assignments with rubric/file attachments, graded-submission modification locks (`403 Forbidden`), and bounded grading (`0..maxMarks`).
  - Attendance session creation restricted to course teachers/admins for actually enrolled students, with per-student filtered session views.
  - Study materials & faculty dossier management with extension, MIME, and payload validation (`FileStorageService`), `X-Content-Type-Options: nosniff` headers, `413` oversized payload rejection, and teacher-owned document isolation.
  - Optional Gemini-backed AI study assistant & quiz generator with deterministic fallback when `GEMINI_API_KEY` is omitted.

---

## Architecture Overview

| Layer | Technology | Count / Layout |
| --- | --- | --- |
| **Backend API** | Java 17, Spring Boot 3.2.5, Spring Data JPA, Spring Security | `182` main classes (`23` controllers, `26` services, `28` repositories, `32` entities/enums, `57` DTOs, `6` security components) |
| **Database** | MariaDB (Aiven SSL or local MariaDB `lms_db`) | `28` tables managed across SQL migrations (`V2`–`V7`) and Hibernate 6 schema mappings |
| **Frontend** | HTML5, CSS3, Vanilla JS + Vite 8 multi-page build tooling | Role portals under `frontend/admin/`, `frontend/teacher/`, `frontend/student/`, `frontend/pages/`, plus mirrored `frontend/public/` assets |
| **Automated Tests** | JUnit 5 + Spring MockMvc + H2 + Direct JDBC + Node `--test` | `79` backend JUnit/MockMvc tests (`15` suites), `7` frontend unit/contract tests (`2` files), plus `MariaDbDirectJdbcVerifier` |

```text
LMS/
├── .env.example                 # Template environment variables (never commit real .env)
├── backend/
│   ├── .env.example             # Backend environment template
│   ├── database/
│   │   ├── data.sql             # Optional idempotent reference data (zero secrets)
│   │   └── migrations/          # Non-destructive SQL migrations V2 through V7
│   ├── pom.xml                  # Backend Maven build descriptor
│   └── src/
│       ├── main/java/com/lms/   # Spring Boot application source (182 Java files)
│       ├── main/resources/      # application.properties, application-prod.properties, aiven-ca.pem
│       └── test/java/com/lms/   # 15 JUnit/MockMvc test classes + MariaDbDirectJdbcVerifier
├── docs/                        # Audit, security, testing, JDBC, API, and changelog reports
├── frontend/
│   ├── admin/, teacher/, student/, pages/, js/, css/, public/
│   ├── tests/                   # Node built-in test runner suites (auth_api & security_contracts)
│   ├── vite.config.ts           # Multi-page Vite bundler config
│   └── package.json             # Frontend dev, test, lint, and build scripts
└── package.json                 # Root frontend convenience scripts
```

---

## Prerequisites

- **Java Development Kit**: JDK 17 (`java -version`)
- **Build Tool**: Apache Maven 3.9+ (`mvn -version`)
- **Database**: MariaDB / MySQL running locally on port `3306` (database `lms_db`) or Aiven MariaDB with TLS
- **Frontend Tooling (optional / for builds & JS tests)**: Node.js 20+ & npm (`node -v`, `npm -v`)

---

## Environment Configuration

All sensitive credentials must be injected through environment variables—never hardcoded in source files or committed `.env` files. Start from the provided template:

```bash
cp .env.example .env
```

Required and optional environment variables:

| Variable | Required | Description |
| --- | --- | --- |
| `JWT_SECRET` | **Yes** | Cryptographically random HS256 secret (minimum 32 bytes / 256 bits; generate on macOS with `openssl rand -base64 32`) |
| `DB_URL` | **Yes** | JDBC URL (defaults cleanly in `application.properties` to `jdbc:mariadb://localhost:3306/lms_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true`) |
| `DB_USERNAME` | Local dev defaults to `root` | MariaDB username |
| `DB_PASSWORD` | Set if required | MariaDB password |
| `HIBERNATE_DDL_AUTO` | No | `update` (local default) or `validate` (strict production/migration verification) |
| `CORS_ALLOWED_ORIGINS` | No | Comma-separated frontend origins (e.g. `http://localhost:5500,http://127.0.0.1:5500`) |
| `GEMINI_API_KEY` | No | Optional Google Gemini API key for AI chat and quiz generation |
| `APP_SEED_ENABLED` | No (`false` default) | Enables `DataInitializer` only when explicitly set to `true` alongside `APP_SEED_ADMIN_PASSWORD` / `APP_SEED_TEACHER_PASSWORD` / `APP_SEED_STUDENT_PASSWORD` |

---

## Database Setup & Migrations

All SQL migrations are non-destructive and preserve existing records (`lms_db` retains all pre-existing data). Apply migrations sequentially if provisioning or upgrading an existing schema:

```bash
mariadb -u root lms_db < backend/database/migrations/V6__jwt_revocation_and_security_hardening.sql
mariadb -u root lms_db < backend/database/migrations/V7__quiz_attempt_unique_constraint.sql
```

See [`backend/README.md`](file:///Users/shankarchaudhary/Desktop/LMS/backend/README.md) for the full `V2`–`V7` migration sequence and schema validation notes.

---

## Running Locally

### 1. Start the Backend (`http://localhost:8080`)

Spring Boot does not automatically parse shell-style `.env` files unless explicitly imported/exported. Either export `JWT_SECRET` directly in your macOS terminal:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export JWT_SECRET="$(openssl rand -base64 32)"
export DB_URL="jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME="root"
export DB_PASSWORD=""

mvn -f backend/pom.xml spring-boot:run
```

Or copy `.env.example` to `.env`, set `JWT_SECRET`, and run `./start-backend.sh` (which sources `.env` safely before invoking Maven):

```bash
./start-backend.sh
```

Verify backend health:

```bash
curl http://localhost:8080/api/health
```

### 2. Start the Frontend (`http://localhost:5500`)

```bash
npm --prefix frontend install
npm --prefix frontend run dev
```

Or open `frontend/index.html` using VS Code Live Server on port `5500` or build static assets with `npm --prefix frontend run build`.

---

## Automated Testing & Verification

```bash
# Backend: full JUnit + MockMvc + H2 + JDBC integration suite (79 tests) and repackaged JAR
JAVA_HOME=/opt/homebrew/opt/openjdk@17 mvn -f backend/pom.xml clean test package

# Frontend: auth/API/security-contract tests (7 tests) + Vite production build
npm --prefix frontend test && npm --prefix frontend run build
```

Detailed test outputs, direct JDBC checks against live MariaDB, security remediations, and API endpoints are documented in [`docs/`](file:///Users/shankarchaudhary/Desktop/LMS/docs):

- [`docs/TECHNICAL_AUDIT_REPORT.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/TECHNICAL_AUDIT_REPORT.md)
- [`docs/SECURITY_AUDIT_REPORT.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/SECURITY_AUDIT_REPORT.md)
- [`docs/TESTING_REPORT.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/TESTING_REPORT.md)
- [`docs/JDBC_VERIFICATION_REPORT.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/JDBC_VERIFICATION_REPORT.md)
- [`docs/API_DOCUMENTATION.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/API_DOCUMENTATION.md)
- [`docs/IMPLEMENTATION_CHANGELOG.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/IMPLEMENTATION_CHANGELOG.md)
- [`docs/FINAL_INDEPENDENT_VERIFICATION_REPORT.md`](file:///Users/shankarchaudhary/Desktop/LMS/docs/FINAL_INDEPENDENT_VERIFICATION_REPORT.md)
