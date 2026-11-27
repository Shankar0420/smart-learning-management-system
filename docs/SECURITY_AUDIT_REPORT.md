# Security Audit Report — Galgotias LMS

## 1. Security Posture Overview

This report documents the security vulnerabilities remediated in Galgotias LMS across authentication, token lifecycle management, access control, file handling, configuration hardening, and client-side security hygiene.

---

## 2. Vulnerability Remediation Matrix

| Area | Vulnerability / Weakness | Severity | Remediation Applied |
| --- | --- | --- | --- |
| **Secrets & Credentials** | Default JWT secret, hardcoded admin registration keys, and seeded plaintext credentials in code/SQL/frontend | **Critical** | Purged all hardcoded keys/passwords; added `.env.example` templates; enforced pre-DB fail-fast validation in `SecurityPropertiesValidator`; gated `DataInitializer` behind `app.seed.enabled=true` |
| **Admin Provisioning** | Public `POST /api/auth/register-admin` and exposed admin registration shortcut UI | **Critical** | Locked `/api/auth/register-admin` to `ADMIN` role (`hasRole('ADMIN')`); removed public UI shortcut; restricted `frontend/pages/register-admin.html` to authenticated admins targeting `POST /api/admin/administrators` |
| **Privilege Escalation** | Public registration payload tampering risk; last-admin / self-deactivation edge cases | **High** | Public registration ignores elevated role requests (`STUDENT` or `TEACHER` only); `UserService` blocks self-deactivation, deactivating primary/last active admin, and invalidates user tokens on deactivation |
| **JWT Lifecycle & Revocation** | Stateless logout did not invalidate active JWTs; password reset and deactivation left valid tokens live | **Critical** | Added unique `jti`, `iss`, and `tokenVersion` claims (`JwtUtils`), `revoked_tokens` DB table (`V6` migration), authenticated `POST /api/auth/logout` persisting `jti` + SHA-256 hash, `JwtAuthenticationFilter` revocation + `tokenVersion` checks, and `tokenVersion` bump on password reset/deactivation/rejection |
| **Faculty IDOR** | Substring lookup could expose another teacher's profile/documents | **High** | Added `getMyProfile`, `updateMyProfile`, `getMyDocuments`, exact ID/email matching, and strict ownership validation on document preview/download/delete |
| **Attendance & Grades IDOR** | Unrelated teachers/students could read attendance sessions or global grades; non-enrolled students could be marked | **High** | Added `EnrollmentService.requireCourseTeacherOrAdmin`, enrollment checks on session records, per-student filtering on student reads, and `GradeRepository.findByCourseTeacherId` teacher scoping |
| **Assessments & Certificates** | Quiz answers/scheduling/negative marking inconsistencies, option-to-question spoofing, concurrent duplicate attempts, overwriting graded assignments, premature certificates | **High** | Server-side calculation with schedule window checks, option ownership check (`QuizService`), `uk_quiz_student` DB unique constraint (`QuizAttempt` / `V7`) returning `409 Conflict` under concurrent submissions, graded assignment lock (`AssignmentService`), `maxMarks` bounds, and `totalLessons > 0 && progressPercentage >= 100` gate (`CertificateService`) |
| **Study Materials & Announcements** | Unpublished material leakage (including dashboard feeds) and unenrolled announcement access | **Medium** | Enforced `published` flag + course enrollment check across material endpoints, student dashboard metrics, and course announcement retrieval |
| **File Security & Upload Abuse** | Potential path traversal, MIME spoofing (`text/html` as `.pdf`), disguised script/binary payloads, oversized upload 500 error | **High** | Enforced canonical root containment, null-byte checks, extension-to-MIME allowlists, executable/HTML/script header blocking (`FileStorageService`), `X-Content-Type-Options: nosniff` on download/preview responses, and `413 Payload Too Large` handling (`GlobalExceptionHandler`) |
| **External AI Integration** | API key appended to query URL and manual JSON string building | **Medium** | Moved key to `x-goog-api-key` HTTP header and serialized payloads cleanly with `ObjectMapper` (`AiAssistantService`) |
| **Exception & Client Leakage** | Verbose internal database/exception leakage; incomplete timer/storage cleanup on logout/`401` | **Medium** | Sanitized error responses in `GlobalExceptionHandler`; centralized interval/storage/cookie cleanup in `auth.clearAuthState()` and `api.fetchBlobUrl()` |

---

## 3. Startup & Token Security Controls Verified

1. **Pre-JPA Fail-Fast Validation**: Starting the packaged Spring Boot application without `JWT_SECRET` aborted with exit code `1` (`IllegalStateException: Startup aborted: JWT_SECRET (app.jwt.secret) must be configured via environment variables.`) before `HikariPool` or Hibernate initialized.
2. **Revocation Persistence & Enforcement**: Verified in `SecurityHardeningAndRevocationIntegrationTest` that logout stores both `token_id` (`jti`) and `token_hash` (SHA-256) in `revoked_tokens`, immediately rejects subsequent API calls and repeated logout attempts with `401 Unauthorized`, rejects wrong-key or malformed JWTs (`401`), and invalidates pre-reset/pre-deactivation JWTs via `tokenVersion`.
3. **Database Protection**: Preserved all `39` existing user rows (`14 ADMIN`, `18 TEACHER`, `7 STUDENT`) across `28` MariaDB tables with zero destructive schema operations.

---

## 4. Galgotias LMS 3.0 Security Controls & Verification

| Control | Implementation | Verification Evidence |
| --- | --- | --- |
| **Exclusive Super Admin (`9905340058`)** | Authorized mobile stored server-side (`SUPER_ADMIN_MOBILE` / `app.super-admin.mobile`, never in frontend JS); DB uniqueness enforced via `users.super_admin_singleton INT NULL UNIQUE` and `Role.SUPER_ADMIN` | `Lms30MobileAndSuperAdminAcceptanceTest`, `AdminRegistrationIntegrationTest`, `frontend/tests/security_contracts.test.js`, MariaDB `E2E` SQL constraint check |
| **Manual-First Password Setup & Lockout** | When `SUPER_ADMIN_INITIAL_PASSWORD` is unset, zero Super Admin is seeded at startup; one-time setup via `/pages/register-admin.html` (`POST /api/auth/super-admin/setup`) locks permanently after first creation (concurrency safe across 2 simultaneous requests) | `Lms30MobileAndSuperAdminAcceptanceTest` (2-thread concurrent setup: `1x 201`, `1x 409`), MariaDB `lms_db_e2e_verify`, live `lms_db` verified `0` users & `/api/auth/super-admin/status` -> `initialized: false` |
| **Super Admin Tamper / Deactivation Protection** | `UserService` rejects deactivating (`403`) or altering mobile (`403`) on `SUPER_ADMIN`; public `/api/auth/register`, `/api/auth/register-teacher`, and blocked `/api/auth/register-admin` prevent privilege escalation | `Lms30MobileAndSuperAdminAcceptanceTest`, `SecurityHardeningAndRevocationIntegrationTest`, `AdminRegistrationIntegrationTest` |
| **Pending / Rejected Account Enforcement** | Student & Teacher self-registrations initialize `PENDING` & `active=false`; `PENDING` and `REJECTED` accounts are blocked at login (`401`) and JWT filter (`401`) | `Phase2SecurityAndApprovalIntegrationTest`, `TeacherRegistrationIntegrationTest`, `Lms30MobileAndSuperAdminAcceptanceTest` |
| **Mobile Uniqueness & Optional Nullable Email** | `MobileNumberUtils` normalizes & strictly validates 10-digit Indian numbers (`[6-9]`/`10`-digit policy consistent with DB `UNIQUE`); empty emails convert to `NULL` in JPA/SQL so multiple accounts omit email cleanly without uniqueness collisions | `AuthIntegrationTest`, `Lms30MobileAndSuperAdminAcceptanceTest`, live MariaDB `lms_db_e2e_verify` |
| **Manual-Verified Recovery & Alerts** | `PasswordResetService` creates `PENDING_VERIFICATION` request with `requested_ip`, alerts `SUPER_ADMIN`, stores only SHA-256 `token_hash` on approval, increments `tokenVersion` on reset/change password; `LoginAttemptMonitorService` logs `SUPER_ADMIN` security alerts on repeated failures | `Phase3CoreFeaturesIntegrationTest`, `Lms30MobileAndSuperAdminAcceptanceTest`, MariaDB E2E `lms_db_e2e_verify` |
| **Credential & Git Hygiene** | `.env`, `backend/.env`, `backups/` are gitignored; `git ls-files` confirms zero tracked `.env` files; `git grep` confirms zero hardcoded secrets/passwords | `git ls-files` & `git grep` security checks verified clean |
