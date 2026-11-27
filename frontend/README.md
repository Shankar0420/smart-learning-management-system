# Galgotias LMS 3.0 — Frontend

Multi-page **HTML5 / CSS3 / Vanilla JavaScript** web client with a **Vite 8** production build pipeline and Node.js contract test suites.

---

## Directory Structure

```text
frontend/
├── index.html                  # Public landing page & role portal cards
├── pages/                      # Mobile auth & onboarding: login, register, register-teacher, register-admin (one-time Super Admin setup), forgot-password, reset-password
├── admin/                      # 20-module Super Admin Control Center (dashboard), Approvals & Directory (users), courses, profile
├── teacher/                    # Faculty portal (dashboard, courses, course-form, course-details, assignments, quizzes, submissions, profile)
├── student/                    # Student portal (dashboard, courses, course-details, learning, assignments, quiz, grades, study-materials, profile)
├── js/                         # Core config.js, api.js, auth.js (SUPER_ADMIN/mobile support), common.js (Change Password dialog, accessible forms) + page controllers
├── css/                        # style.css, components.css (:user-invalid, password toggles, native <dialog>, responsive tables), auth.css, dashboard.css, responsive.css
├── public/                     # Synchronized static mirror (checked by tests/security_contracts.test.js)
├── tests/                      # auth_api.test.js & security_contracts.test.js (Node --test)
├── vite.config.ts              # 28-page multi-entry Vite config
└── package.json                # npm dev, build, preview, test, lint scripts
```

---

## LMS 3.0 UI & Security Highlights

- **10-Digit Mobile Authentication UI**:
  - `pages/login.html` accepts a 10-digit Indian mobile number (`inputmode="numeric"`, `pattern="\d{10}"`), password with accessible Show/Hide visibility toggle (`aria-pressed`), and `rememberMe` checkbox, posting `{ mobileNumber, password, rememberMe }` to `POST /api/auth/login`.
  - No authorized Super Admin mobile number or default password is ever embedded in frontend HTML or JavaScript.
- **One-Time Super Admin Initial Setup (`pages/register-admin.html`)**:
  - Checks `GET /api/auth/super-admin/status`. When `{ initialized: false }`, allows one-time password creation via `POST /api/auth/super-admin/setup`. Once initialized, the setup form disables permanently and links to Super Admin Sign In.
- **Student & Teacher Registration + Pending Approval**:
  - `pages/register.html` captures full student academic profile + mobile number + optional email (`PENDING_APPROVAL`, Student ID = `mobileNumber`).
  - `pages/register-teacher.html` captures full faculty profile + mobile number + optional email (`PENDING_APPROVAL`, Teacher ID = `mobileNumber`).
- **20-Module Super Admin Control Center (`admin/dashboard.html`, `admin/users.html`)**:
  - Tabbed governance console for registration approvals/rejections (reason dialog), one-time password recovery approval (single-display reset code dialog), academic oversight, university announcements, calendar events, security alerts, notifications, audit logs, SQL backup verification, and system health.
- **Profiles & Authenticated Password Change**:
  - `student/profile.html`, `teacher/profile.html`, and `admin/profile.html` render live `GET /api/users/me` data (displaying Student ID / Teacher ID = `mobileNumber`, optional email fallback `"Not provided"`) and expose a shared Change Password `<dialog>` (`POST /api/auth/change-password`).

---

## Development, Testing & Production Build

```bash
# Development server (http://localhost:5500)
npm --prefix frontend run dev

# Frontend unit & security-contract tests (8/8 passing)
npm --prefix frontend test

# Production build (28 HTML pages -> frontend/dist/)
npm --prefix frontend run build
```

Any edits under `frontend/` must remain mirrored cleanly inside `frontend/public/` (verified automatically by `frontend/tests/security_contracts.test.js`).
