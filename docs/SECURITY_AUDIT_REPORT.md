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
