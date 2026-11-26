# API Documentation — Galgotias LMS

Base URL: `http://localhost:8080` (development)  
Authentication Header (protected endpoints): `Authorization: Bearer <jwt>`

---

## 1. Health & Auth (`/api/health`, `/api/auth`, `/api/users`)

| Method | Endpoint | Access | Notes |
| --- | --- | --- | --- |
| `GET` | `/api/health` | Public | Returns service timestamp, `app`, and `status: UP` |
| `POST` | `/api/auth/register` | Public | Registers a `STUDENT` account (`PENDING` approval) |
| `POST` | `/api/auth/register-teacher` | Public | Registers a `TEACHER` application (`PENDING` approval) |
| `POST` | `/api/auth/register-admin` | Disabled (`ADMIN` filter -> `403`) | Returns `401` unauthenticated; blocked unconditionally with `403 Forbidden` for all roles (including `ADMIN`); use `POST /api/admin/administrators` |
| `POST` | `/api/auth/login` | Public | Authenticates user and returns JWT + profile summary |
| `POST` | `/api/auth/logout` | Authenticated | Persists token `jti` + SHA-256 hash into `revoked_tokens` |
| `POST` | `/api/auth/forgot-password` | Public | Creates password reset token |
| `GET` | `/api/auth/verify-reset-token` | Public | Validates reset token status |
| `POST` | `/api/auth/reset-password` | Public | Resets password and increments `tokenVersion` |
| `GET` | `/api/users/me` | Authenticated | Returns current user profile |

---

## 2. Administration & Audit Logs (`/api/admin`)

All endpoints under `/api/admin` require `@PreAuthorize("hasRole('ADMIN')")`:

- Dashboard & Courses: `GET /api/admin/dashboard`, `GET /api/admin/courses`
- User Management: `GET /api/admin/users`, `GET /api/admin/users/search`
- Approvals: `GET /api/admin/students`, `GET /api/admin/students/pending`, `PUT /api/admin/students/{id}/approve`, `PUT /api/admin/students/{id}/reject`, `GET /api/admin/teachers`, `GET /api/admin/teachers/pending`, `PUT /api/admin/teachers/{id}/approve`, `PUT /api/admin/teachers/{id}/reject`
- Account Status & Admin Provisioning: `PUT /api/admin/users/{id}/activate`, `PUT /api/admin/users/{id}/deactivate`, `GET /api/admin/administrators`, `POST /api/admin/administrators`
- Audit Trail: `GET /api/admin/audit-logs`

---

## 3. Faculty & Teacher Portal (`/api/faculty`, `/api/teacher`)

| Method | Endpoint | Access | Notes |
| --- | --- | --- | --- |
| `GET` | `/api/teacher/dashboard` | `TEACHER` | Faculty overview metrics (`SecurityConfig` restricts `/api/teacher/**` strictly to `TEACHER`) |
| `GET` | `/api/teacher/courses` | `TEACHER` | Teacher-owned courses (`SecurityConfig` restricts `/api/teacher/**` strictly to `TEACHER`) |
| `GET` | `/api/teacher/profile/stats` | `TEACHER` | Teacher profile statistics (`SecurityConfig` restricts `/api/teacher/**` to `TEACHER`) |
| `GET` | `/api/faculty/me` | `TEACHER`, `ADMIN` | Exact self-scoped faculty profile |
| `PUT` | `/api/faculty/me/profile` | `TEACHER`, `ADMIN` | Self-scoped profile update |
| `POST` | `/api/faculty/documents` | `TEACHER`, `ADMIN` | Multipart faculty document upload (extension, MIME & payload validated; `413` >50MB) |
| `GET` | `/api/faculty/documents` | `TEACHER`, `ADMIN` | Own uploaded documents only |
| `GET` | `/api/faculty/documents/{id}/preview` | `TEACHER`, `ADMIN` | Owner or `ADMIN` only; sanitized path & `X-Content-Type-Options: nosniff` |
| `GET` | `/api/faculty/documents/{id}/download` | `TEACHER`, `ADMIN` | Owner or `ADMIN` only; safe filename header & `nosniff` |
| `DELETE` | `/api/faculty/documents/{id}` | `TEACHER`, `ADMIN` | Owner or `ADMIN` only |
| `GET` | `/api/admin/faculty` | `ADMIN` | Lists all faculty members |
| `GET` / `PUT` | `/api/admin/faculty/{id}` | `ADMIN` | Faculty detail view/update |
| `PUT` | `/api/admin/faculty/{id}/status` | `ADMIN` | Toggle faculty status (invalidates tokens when deactivated) |
| `GET` | `/api/admin/faculty/{id}/documents` | `ADMIN` | Admin review of a faculty member's documents |

---

## 4. Courses, Modules, Lessons & Student Portal

- **Courses (`/api/courses`)**:
  - `GET /api/courses`, `GET /api/courses/{id}` (inactive courses hidden from unauthorized users)
  - `POST /api/courses`, `PUT /api/courses/{id}`, `DELETE /api/courses/{id}` (`TEACHER` owner or `ADMIN`)
  - `POST /api/courses/{id}/enroll` (`STUDENT`)
  - `GET /api/courses/{id}/modules`, `POST /api/courses/{id}/modules`
  - `GET /api/courses/{id}/quizzes`, `POST /api/courses/{id}/quizzes`
  - `GET /api/courses/{id}/assignments`, `POST /api/courses/{id}/assignments`, `POST /api/courses/{id}/assignments/upload`
  - `GET /api/courses/{id}/progress` (`STUDENT` enrolled)
- **Modules & Lessons (`/api/modules`, `/api/lessons`)**:
  - `PUT /api/modules/{id}`, `DELETE /api/modules/{id}`, `GET /api/modules/{id}/lessons`, `POST /api/modules/{id}/lessons`
  - `GET /api/lessons/{id}`, `PUT /api/lessons/{id}`, `DELETE /api/lessons/{id}`, `POST /api/lessons/{id}/complete` (`STUDENT`)
- **Student (`/api/student`)**: `GET /api/student/dashboard`, `GET /api/student/courses` (`STUDENT`)

---

## 5. Assignments & Quizzes (`/api/assignments`, `/api/quizzes`)

- **Assignments (`/api/assignments`)**:
  - `GET /api/assignments`, `GET /api/assignments/{id}`, `PUT /api/assignments/{id}`, `DELETE /api/assignments/{id}`
  - `POST /api/assignments/{id}/submit`, `POST /api/assignments/{id}/submit-file`, `GET /api/assignments/{id}/my-submission` (`STUDENT` enrolled; rejects overwriting graded submissions with `403`)
  - `GET /api/assignments/{id}/attachment`, `GET /api/assignments/submissions/{id}/file`
  - `GET /api/assignments/{id}/submissions`, `POST /api/assignments/submissions/{id}/grade` (`TEACHER` course owner or `ADMIN`; enforces `0 <= marks <= maxMarks`)
- **Quizzes (`/api/quizzes`)**:
  - `POST /api/quizzes/generate-ai`, `GET /api/quizzes/{id}`, `PUT /api/quizzes/{id}`, `PUT /api/quizzes/{id}/publish`, `DELETE /api/quizzes/{id}`
  - `POST /api/quizzes/{id}/questions`, `DELETE /api/quizzes/questions/{questionId}`
  - `POST /api/quizzes/{id}/submit` (`STUDENT` enrolled; enforces schedule window, option-question match, negative marking, `409 Conflict` on duplicate attempt)
  - `GET /api/quizzes/{id}/attempts` (teacher owner or student's own attempt)

---

## 6. Study Materials, Attendance, Grades, Certificates & Collaboration

- **Study Materials (`/api`)**:
  - `POST /api/courses/{courseId}/materials`, `PUT /api/materials/{id}`, `PUT /api/materials/{id}/replace-file`, `DELETE /api/materials/{id}`, `GET /api/teacher/materials`
  - `GET /api/courses/{courseId}/materials`, `GET /api/materials/search`, `POST /api/materials/{id}/bookmark`, `GET /api/materials/bookmarks`, `GET /api/materials/{id}/preview` (`nosniff`), `GET /api/materials/{id}/download` (`nosniff`; uploads enforce extension + MIME + payload safety & `50MB`/`413` limit)
- **Attendance (`/api/attendance`)**:
  - `POST /api/attendance/courses/{courseId}/sessions`, `GET /api/attendance/courses/{courseId}/sessions`, `GET /api/attendance/sessions/{sessionId}`, `PUT /api/attendance/sessions/{sessionId}/records/{studentId}`, `GET /api/attendance/my-summary`
- **Grades & Certificates (`/api/grades`, `/api/certificates`)**:
  - `GET /api/grades` (role-scoped to admin/own courses/own student grades)
  - `GET /api/certificates/my-certificates`, `POST /api/certificates/courses/{courseId}/generate`, `GET /api/certificates/verify/{code}`
- **Announcements, Notifications, Discussions, Calendar, Analytics & AI**:
  - Announcements: `POST /api/announcements`, `GET /api/announcements`, `GET /api/announcements/course/{courseId}`, `DELETE /api/announcements/{id}`
  - Notifications: `GET /api/notifications`, `GET /api/notifications/unread-count`, `PUT /api/notifications/{id}/read`, `PUT /api/notifications/read-all`
  - Discussions: `GET /api/discussions/courses/{courseId}`, `GET /api/discussions/threads/{threadId}`, `POST /api/discussions/courses/{courseId}`, `POST /api/discussions/threads/{threadId}/replies`, `PUT /api/discussions/threads/{threadId}/pin`, `PUT /api/discussions/replies/{replyId}/accept`, `DELETE /api/discussions/threads/{threadId}`
  - Calendar: `GET /api/calendar/events`, `POST /api/calendar/events`, `DELETE /api/calendar/events/{id}`
  - Analytics & AI: `GET /api/analytics/student`, `GET /api/analytics/admin`, `POST /api/ai/chat`
