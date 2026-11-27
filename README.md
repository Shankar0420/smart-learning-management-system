# Galgotias LMS 3.0 — University Learning Management System

A university-grade **Learning Management System (LMS)** built with **Java 17**, **Spring Boot 3.2.5**, **Spring Security (Stateless JWT + Persistent Token Revocation)**, **MariaDB (`lms_db`)**, and a **multi-page HTML5 / CSS3 / Vanilla JavaScript + Vite 8** frontend.

Galgotias LMS 3.0 introduces **10-digit Indian mobile number + password authentication**, **optional nullable email**, a **single protected Super Administrator (`SUPER_ADMIN`)**, **centralized registration approval/rejection**, **manual-verified password recovery**, **failed-login security alerts**, and a **20-module Super Admin Control Center** while preserving every existing academic module and database schema relationship.

---

## Key Features (LMS 3.0)

- **Mobile Number & Password Authentication**:
  - Users sign in with a unique **10-digit Indian mobile number** (`mobileNumber` as login ID & JWT `sub`) plus BCrypt-hashed password (no OTP authentication).
  - For approved accounts, `Student ID` and `Teacher ID` display the user's unique 10-digit mobile number (while keeping immutable internal database primary keys).
  - Optional `email` (`VARCHAR(255) NULL UNIQUE`): empty strings normalize cleanly to `NULL`, allowing multiple users without email while still preventing duplicate non-null emails.
- **Exclusive Protected Super Administrator (`SUPER_ADMIN`)**:
  - Exactly one Super Administrator is permitted (`users.super_admin_singleton INT NULL UNIQUE`), authorized exclusively for mobile number configured via server-side `SUPER_ADMIN_MOBILE` (default `9905340058`, never exposed in frontend JS).
  - **One-Time Setup**: With `SUPER_ADMIN_INITIAL_PASSWORD` left unset in local environments, first-time setup is performed manually at `/pages/register-admin.html` (`GET /api/auth/super-admin/status` + `POST /api/auth/super-admin/setup`). Once created, setup locks permanently and returns `409 Conflict` to subsequent attempts.
  - Protected against self/admin deactivation or mobile tampering (`403 Forbidden`).
- **Centralized Registration Approval & Manual Password Recovery**:
  - Student (`POST /api/auth/register`) and Teacher (`POST /api/auth/register-teacher`) self-registrations enter `PENDING` approval and cannot log in (`401`) or access protected endpoints (`401`/`403`) until approved by `SUPER_ADMIN`.
  - Rejections support optional reason tracking (`rejectionReason`); `REJECTED` accounts stay blocked from login.
  - Forgot Password (`POST /api/auth/forgot-password`) queues a `PENDING_VERIFICATION` recovery request for `SUPER_ADMIN`, who verifies identity and issues a single-use SHA-256-hashed one-time reset code (`POST /api/admin/password-recovery/{id}/approve`).
- **20-Module Super Admin Control Center & Security Monitoring**:
  - Unified dashboard covering Overview KPIs, Pending/Approved/Rejected Students & Teachers, Password Recovery Queue, Courses, Study Materials, Quizzes & Attempts, Assignments & Submissions, Attendance Sessions, Grades, Faculty Documents, Academic Calendar, Announcements, Discussion Forums, Security Alerts (repeated failed login monitor), System Notifications, Audit Logs, SQL Backup Status, and System Health.
- **Hardened JWT Authentication & Persistent Revocation**:
  - HS256 JWTs (`jjwt` `0.12.5`) with `jti`, `iss`, `tokenVersion`, and optional extended TTL (`rememberMe`).
  - `POST /api/auth/logout` persists token IDs and SHA-256 digests in `revoked_tokens`.
  - Password reset, authenticated password change (`POST /api/auth/change-password`), deactivation, and rejection increment `tokenVersion` to immediately invalidate all prior JWTs.
- **Academic Modules & File Security**:
  - Courses, modules, lessons, completion certificates (`progressPercentage >= 100` & `totalLessons > 0`), timed quizzes (`uk_quiz_student` concurrency guard, negative marking, hidden answers), assignments (graded locks & deadline checks), attendance ownership isolation, faculty document vaults, extension/MIME/header checks (`X-Content-Type-Options: nosniff`, `413 Payload Too Large`), and optional Gemini AI assistant (`GEMINI_API_KEY`) with deterministic fallback.

---

## Architecture Overview

| Layer | Technology | Footprint / Layout |
| --- | --- | --- |
| **Backend API** | Java 17, Spring Boot 3.2.5, Spring Data JPA, Spring Security | `190` main Java files (`23` controllers, `28` services, `28` repositories, `32` entities/enums, `61` DTOs, `6` security, `4` config, `6` exception handlers, `1` mobile util, `1` `LmsApplication`) |
| **Database** | MariaDB (`lms_db`) + H2 (`test`) | `28` InnoDB tables, `42` foreign keys, non-destructive SQL migrations `V2`–`V8` |
| **Frontend** | HTML5, CSS3, Vanilla JS + Vite 8.3.2 | `28` HTML entrypoints across `frontend/pages/`, `admin/`, `teacher/`, `student/`, plus synchronized `frontend/public/` |
| **Automated Tests** | JUnit 5 + Spring MockMvc + H2 + MariaDB + Node `--test` | `84` backend tests across `16` active test suites (`+1` `MariaDbDirectJdbcVerifier`), `8` frontend Node tests |

---

## Prerequisites

- **JDK 17** (`JAVA_HOME=/opt/homebrew/opt/openjdk@17`)
- **Apache Maven 3.9+** (`mvn -version`)
- **MariaDB** on port `3306` (`lms_db`)
- **Node.js 20+ & npm** (`node -v`, `npm -v`)

---

## Environment Configuration

Copy the template without committing `.env`:

```bash
cp .env.example .env
```

Key environment variables ([`.env.example`](file:///Users/shankarchaudhary/Desktop/LMS/.env.example)):

| Variable | Required | Description |
| --- | --- | --- |
| `JWT_SECRET` | **Yes** | Random HS256 secret (`>= 32` UTF-8 bytes; e.g., `openssl rand -base64 32`). Validated pre-JPA by [`SecurityPropertiesValidator`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/config/SecurityPropertiesValidator.java) |
| `DB_URL` | **Yes** | JDBC URL (defaults to `jdbc:mariadb://localhost:3306/lms_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true`) |
| `DB_USERNAME` / `DB_PASSWORD` | Local dev `root` / empty | MariaDB credentials |
| `SUPER_ADMIN_MOBILE` | Defaults `9905340058` | Server-side authorized 10-digit Super Admin mobile number |
| `SUPER_ADMIN_INITIAL_PASSWORD` | Optional | Leave blank for manual setup at `/pages/register-admin.html`; optionally set for headless provisioning |
| `HIBERNATE_DDL_AUTO` | No (`update` dev / `validate` prod) | Set `validate` to enforce strict schema validation against `lms_db` |
| `CORS_ALLOWED_ORIGINS` | No | Allowed frontend origins (`http://localhost:5500,http://127.0.0.1:5500`) |
| `GEMINI_API_KEY` | No | Optional Google Gemini API key |
| `APP_SEED_ENABLED` | `false` default | Test-only fixture seeding flag (keep `false` in live environments) |

---

## Fresh Database Reset & V8 Migration Status

The authorized LMS 3.0 clean reset was executed transactionally on live MariaDB `lms_db` after verifying external backups (`backups/pre_reset_lms_db_20261127.sql` SHA-256 `2371a500a26ba25eb92889df4707a6bf1a5cfc480767ea427c76a620b10c65e2`, and `21` legacy upload files archived to `backups/pre_reset_uploads_20261127/`):
- All `28` tables and `42` foreign keys remain intact (`V8__lms_3_0_mobile_auth_and_super_admin.sql` applied).
- All `27` data/user tables hold `0` rows (`users = 0`), `id_sequences` holds `STU_2026 = 0` & `TEA_2026 = 0`, and `backend/uploads/` contains `0` leftover test files.

> Do **not** re-run `backend/database/reset_lms_3_0.sql` unless an intentional clean wipe is explicitly authorized.

---

## Running Locally & Super Admin First-Time Setup

### 1. Start the Backend (`http://localhost:8080`)

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export JWT_SECRET="$(openssl rand -base64 32)"
export DB_URL="jdbc:mariadb://localhost:3306/lms_db?useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME="root"
export DB_PASSWORD=""
export SUPER_ADMIN_MOBILE="9905340058"

mvn -f backend/pom.xml spring-boot:run
```

Or copy `.env.example` to `.env`, set `JWT_SECRET`, and run [`./start-backend.sh`](file:///Users/shankarchaudhary/Desktop/LMS/start-backend.sh).

### 2. Start the Frontend (`http://localhost:5500`)

```bash
npm --prefix frontend install
npm --prefix frontend run dev
```

### 3. Complete One-Time Super Admin Setup

1. Open `/pages/register-admin.html` while the backend is running.
2. Enter the authorized mobile number (`9905340058`) and manually choose your strong password + confirmation.
3. Submit to `POST /api/auth/super-admin/setup` — the Super Admin account is created, the setup page locks permanently, and you can sign in at `/pages/login.html?role=SUPER_ADMIN`.

---

## Student & Teacher Registration Workflow

1. **Register**: Students use `/pages/register.html` (`POST /api/auth/register`) and Faculty use `/pages/register-teacher.html` (`POST /api/auth/register-teacher`) with a 10-digit mobile number, password, and optional email. Accounts start with `approvalStatus = PENDING` and `active = false`.
2. **Review**: The Super Administrator reviews applicants in `/admin/dashboard.html` or `/admin/users.html` and clicks **Approve** (`Student ID` / `Teacher ID` becomes their 10-digit mobile number) or **Reject** (with optional rejection reason).
3. **Sign In & Recovery**: Approved users sign in at `/pages/login.html` with mobile number + password. Forgotten passwords follow the manual Super Admin verification workflow via `/pages/forgot-password.html` -> Super Admin approval -> `/pages/reset-password.html`.

---

## Automated Verification Summary

```bash
# Backend: 84/84 tests + executable JAR
JAVA_HOME=/opt/homebrew/opt/openjdk@17 mvn -f backend/pom.xml clean test package

# Frontend: 8/8 unit/contract tests + 28-page Vite production build
npm --prefix frontend test && npm --prefix frontend run build
```

Detailed test, security, API, and database reports reside in [`docs/`](file:///Users/shankarchaudhary/Desktop/LMS/docs/).
