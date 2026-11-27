# API Documentation — Galgotias LMS 3.0

Base URL: `http://localhost:8080`  
Authentication Header (protected endpoints): `Authorization: Bearer <jwt>` (JWT `sub` = 10-digit `mobileNumber`)

---

## 1. Health, Super Admin Setup & Mobile Authentication (`/api/health`, `/api/auth`, `/api/users`)

| Method | Endpoint | Access | Payload / Response Notes |
| --- | --- | --- | --- |
| `GET` | `/api/health` | Public | Returns `{ app: "Galgotias LMS", status: "UP", timestamp }` |
| `GET` | `/api/auth/super-admin/status` | Public | Returns `{ initialized: boolean }` |
| `POST` | `/api/auth/super-admin/setup` | Public (One-Time Lock) | Body `{ name?, mobileNumber, password, confirmPassword }`; `201` only when server-configured `SUPER_ADMIN_MOBILE` matches & zero `SUPER_ADMIN` exists; returns `403` wrong mobile, `409` once initialized, `400` mismatch/invalid |
| `POST` | `/api/auth/login` | Public | Body `{ mobileNumber, password, rememberMe? }`; returns JWT + `{ id, name, mobileNumber, email, role, studentId, teacherId, professionalId, approvalStatus }` (`401` on bad credentials/pending/rejected/deactivated; triggers failed-login security alert threshold) |
| `POST` | `/api/auth/register` | Public | Registers `STUDENT` (`name`, `mobileNumber`, optional `email`, `password`, `confirmPassword`, `enrollmentNumber`, `university`, `department`, `courseName`, `branch`, `semester`, `section`, `academicYear`); returns `201` with `approvalStatus: PENDING` and no JWT |
| `POST` | `/api/auth/register-teacher` | Public | Registers `TEACHER` (`name`, `mobileNumber`, optional `email`, `employeeId`, `department`, `designation`, `qualification`, `specialization`, `joiningDate`, `password`, `confirmPassword`); returns `201` with `approvalStatus: PENDING` |
| `POST` | `/api/auth/register-admin` | Blocked (`401`/`403`) | Removed from LMS 3.0; returns `401` unauthenticated / `403 Forbidden` authenticated |
| `POST` | `/api/auth/logout` | Authenticated | Persists `jti` + SHA-256 token hash in `revoked_tokens` |
| `POST` | `/api/auth/change-password` | Authenticated | Body `{ currentPassword, newPassword, confirmPassword }`; verifies current password, updates BCrypt hash, increments `tokenVersion` |
| `POST` | `/api/auth/forgot-password` | Public | Body `{ mobileNumber }`; queues manual `PENDING_VERIFICATION` recovery request & notifies `SUPER_ADMIN` |
| `GET` | `/api/auth/verify-reset-token` | Public | Query `?token=...`; returns `{ valid: boolean }` after verifying SHA-256 `tokenHash`, `APPROVED` state, unused, and unexpired |
| `POST` | `/api/auth/reset-password` | Public | Body `{ mobileNumber?, token, newPassword, confirmPassword? }`; resets password, marks token used, increments `tokenVersion` |
| `GET` | `/api/users/me` | Authenticated | Returns full current `UserResponse` |

---

## 2. Super Administrator Control Center & Approvals (`/api/admin`)

Strict governance endpoints require `SUPER_ADMIN` (`@PreAuthorize("hasRole('SUPER_ADMIN')")` + `SecurityConfig` locks), with academic supervision accessible cleanly:

- **Dashboard & Overview**:
  - `GET /api/admin/dashboard`: Counts students, teachers, courses, enrollments, pending teachers/students, rejected registrations, pending password recoveries, active/inactive accounts, materials, quizzes, assignments, security alerts.
  - `GET /api/admin/overview/academics`: Unified stats + recent materials, quizzes, assignments, attendance sessions, grades, faculty documents, and discussions.
- **Registrations & User Directory (`SUPER_ADMIN`)**:
  - `GET /api/admin/registrations`: Grouped `{ pendingStudents, pendingTeachers, approvedStudents, approvedTeachers, rejectedRegistrations }`.
  - `GET /api/admin/users`, `GET /api/admin/users/search?q=`, `GET /api/admin/users/rejected`
  - `GET /api/admin/students`, `GET /api/admin/students/pending`, `PUT /api/admin/students/{id}/approve`, `PUT /api/admin/students/{id}/reject` (accepts optional `{ reason }`)
  - `GET /api/admin/teachers`, `GET /api/admin/teachers/pending`, `PUT /api/admin/teachers/{id}/approve`, `PUT /api/admin/teachers/{id}/reject` (accepts optional `{ reason }`)
  - `PUT /api/admin/users/{id}/activate`, `PUT /api/admin/users/{id}/deactivate` (blocks deactivating `SUPER_ADMIN` or self -> `403`), `PUT /api/admin/users/{id}/mobile` (`SUPER_ADMIN` tamper blocked `403`)
  - `GET /api/admin/administrators`, `POST /api/admin/administrators` (enforces exclusive `SUPER_ADMIN` rule)
- **Manual Password Recovery Queue (`SUPER_ADMIN`)**:
  - `GET /api/admin/password-recovery`
  - `POST /api/admin/password-recovery/{id}/approve`: Issues & returns single-use `oneTimeResetCode` once (stores SHA-256 `tokenHash`)
  - `POST /api/admin/password-recovery/{id}/reject`: Accepts optional `{ reason }`
- **Security Alerts, Audit Logs, Backup & Health (`SUPER_ADMIN`)**:
  - `GET /api/admin/security-alerts`
  - `GET /api/admin/audit-logs`
  - `GET /api/admin/system/backup-status`
  - `GET /api/admin/system/health`
- **Courses**: `GET /api/admin/courses`

---

## 3. Faculty & Teacher Portal (`/api/faculty`, `/api/teacher`)

| Method | Endpoint | Access | Notes |
| --- | --- | --- | --- |
| `GET` | `/api/teacher/dashboard` | `TEACHER` | Faculty overview metrics (`SecurityConfig` restricts `/api/teacher/**` strictly to `TEACHER`) |
| `GET` | `/api/teacher/courses` | `TEACHER` | Teacher-owned courses |
| `GET` | `/api/teacher/profile/stats` | `TEACHER` | Teacher profile metrics |
| `GET` | `/api/faculty/me` | `TEACHER`, `ADMIN`, `SUPER_ADMIN` | Self-scoped faculty profile (exact mobile/login match) |
| `PUT` | `/api/faculty/me/profile` | `TEACHER`, `ADMIN`, `SUPER_ADMIN` | Self-scoped profile update |
| `POST` / `GET` | `/api/faculty/documents` | `TEACHER`, `ADMIN`, `SUPER_ADMIN` | Multipart faculty document upload (`413` >50MB) and own-docs list |
| `GET` / `DELETE` | `/api/faculty/documents/{id}` (`/preview`, `/download`) | Owner / `ADMIN` / `SUPER_ADMIN` | Sanitized filenames + `X-Content-Type-Options: nosniff` |
| `GET` / `PUT` | `/api/admin/faculty`, `/api/admin/faculty/{id}`, `.../status`, `.../documents` | `ADMIN`, `SUPER_ADMIN` | Faculty admin directory (blocks modifying `SUPER_ADMIN`) |

---

## 4. Courses, Modules, Lessons & Student Portal

- **Courses (`/api/courses`)**:
  - `GET /api/courses`, `GET /api/courses/{id}` (inactive courses hidden from unauthorized users)
  - `POST /api/courses`, `PUT /api/courses/{id}`, `DELETE /api/courses/{id}` (`TEACHER` owner or `ADMIN`/`SUPER_ADMIN`)
  - `POST /api/courses/{id}/enroll` (`STUDENT`), `GET /api/courses/{id}/progress` (`STUDENT` enrolled)
  - `GET`/`POST` `/api/courses/{id}/modules`, `/quizzes`, `/assignments`, `/assignments/upload`
- **Modules & Lessons (`/api/modules`, `/api/lessons`)**:
  - `PUT`/`DELETE /api/modules/{id}`, `GET`/`POST /api/modules/{id}/lessons`
  - `GET`/`PUT`/`DELETE /api/lessons/{id}`, `POST /api/lessons/{id}/complete` (`STUDENT`)
- **Student (`/api/student`)**: `GET /api/student/dashboard`, `GET /api/student/courses` (`STUDENT`)

---

## 5. Assignments, Quizzes, Study Materials, Attendance, Grades, Certificates & Collaboration

- **Assignments (`/api/assignments`)**: CRUD + `/submit`, `/submit-file`, `/my-submission`, `/attachment`, `/submissions`, `/submissions/{id}/file`, `/submissions/{id}/grade` (deadline enforcement, graded lock `403`, `0..maxMarks`).
- **Quizzes (`/api/quizzes`)**: `/generate-ai`, CRUD, `/publish`, `/questions`, `/submit` (`uk_quiz_student` concurrency guard `409`, schedule window `400`, negative marking), `/attempts`.
- **Study Materials (`/api`)**: `/courses/{courseId}/materials`, `/materials/search`, `/materials/bookmarks`, `/materials/{id}/bookmark`, `/materials/{id}/preview`, `/materials/{id}/download` (`nosniff`), `/materials/{id}/replace-file`, `/teacher/materials`.
- **Attendance (`/api/attendance`)**: Session CRUD (`/courses/{courseId}/sessions`, `/sessions/{sessionId}/records/{studentId}`), student self-filtered `GET /api/attendance/my-summary`.
- **Grades & Certificates (`/api/grades`, `/api/certificates`)**: Role-scoped `GET /api/grades`; certificate generation gated at `100%` course completion + public `/api/certificates/verify/{code}`.
- **Announcements, Notifications, Discussions, Academic Calendar, Analytics & AI**:
  - `/api/announcements/**`, `/api/notifications/**`, `/api/discussions/**`, `/api/calendar/events/**`, `/api/analytics/{student,admin}`, `/api/ai/chat`.
