# Galgotias LMS — Frontend

Multi-page **HTML5 / CSS3 / Vanilla JavaScript** web client with a **Vite 8** build pipeline and Node.js contract tests.

---

## Directory Structure

```text
frontend/
├── index.html                  # Public landing page & course catalog entry
├── pages/                      # Auth & onboarding (login, register, register-teacher, register-admin, forgot-password, reset-password)
├── admin/                      # Admin portal (dashboard, users, courses, profile)
├── teacher/                    # Faculty portal (dashboard, courses, course-form, course-details, assignment-management, quiz-management, submissions, profile)
├── student/                    # Student portal (dashboard, courses, course-details, learning, assignments, quiz, grades, study-materials, profile)
├── js/                         # Shared core (config.js, auth.js, api.js, common.js) + page controllers
├── css/                        # Modular portal stylesheets
├── public/                     # Synchronized static mirror served by Vite
├── tests/                      # Node built-in test runner suites (auth_api.test.js, security_contracts.test.js)
├── vite.config.ts              # Multi-page HTML entrypoint build config
└── package.json                # npm dev, build, preview, test, and lint scripts
```

---

## Security & API Contract Highlights

- **Zero Hardcoded Secrets or Demo Credentials**: Public pages and client scripts contain no hardcoded admin registration keys, seeded passwords, or quick-fill credential shortcuts.
- **Role-Guarded Admin Creation**: `pages/register-admin.html` strictly enforces `window.auth.requireRole("ADMIN")` and submits to `POST /api/admin/administrators`. The public `POST /api/auth/register-admin` path is no longer used by the frontend.
- **Reliable Auth Lifecycle & 401 Handling (`js/auth.js`, `js/api.js`)**:
  - `auth.logout()` calls `POST /api/auth/logout` with the active `Bearer` token before clearing `localStorage`, `sessionStorage`, auth cookies, and polling intervals (`_backendHealthInterval`, `_notificationPollInterval`).
  - Both JSON (`api.request`) and authenticated file/blob helpers (`api.fetchBlobUrl`, `api.download`) enforce consistent `401 Unauthorized` session cleanup and login redirection.
- **Repaired Module Contracts**:
  - Notifications (`js/common.js`): reads `unreadCount` / `readStatus` and marks all read via `PUT /api/notifications/read-all`.
  - Study materials (`js/student/study-materials.js`): searches via `/api/materials/search?keyword=` and renders authenticated previews via `window.api.fetchBlobUrl`.
  - Grades & Certificates (`js/student/grades.js`): loads enrolled courses from `/api/student/courses` and triggers certificate generation at `POST /api/certificates/courses/{courseId}/generate`.
  - Faculty profile (`js/teacher/profile.js`): uses exact self-scoped `/api/faculty/me`, `/api/faculty/me/profile`, and `/api/faculty/documents`.
  - Course discussions (`js/student/learning.js`): uses `/api/discussions/courses/{courseId}` with `replyCount`, `authorName`, and `acceptedSolution`.

---

## Development, Testing & Production Build

```bash
# Start development server on http://localhost:5500
npm --prefix frontend run dev

# Run frontend auth & security contract test suite (7 tests)
npm --prefix frontend test

# Build multi-page production bundle to frontend/dist/
npm --prefix frontend run build
```

When modifying shared pages or JS modules in `frontend/`, keep the mirrored files under `frontend/public/` synchronized—enforced automatically by `tests/security_contracts.test.js`.
