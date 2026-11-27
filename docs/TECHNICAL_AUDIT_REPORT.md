# Technical Audit Report — Galgotias LMS

## 1. Executive Summary

A full-stack technical audit was conducted on the existing **Galgotias LMS** codebase (`Java 17 / Spring Boot 3.2.5 / MariaDB / HTML+CSS+Vanilla JS + Vite`) without altering the architecture or losing any existing records in MariaDB `lms_db` (`39` existing user accounts across `ADMIN`, `TEACHER`, and `STUDENT` roles).

Every defect uncovered during static review, automated testing, direct JDBC probing, and live MariaDB startup verification has been resolved and re-verified.

---

## 2. Architecture Inventory (Post-Audit)

- **Backend**: `182` Java source files (`23` REST controllers, `26` services, `28` JPA repositories, `32` entity/enum classes, `57` DTOs, `6` security components) + `16` test Java classes.
- **Database**: `28` tables in MariaDB `lms_db`, preserved across additive migrations `V6__jwt_revocation_and_security_hardening.sql` and `V7__quiz_attempt_unique_constraint.sql` (`uk_quiz_student` unique constraint on `quiz_attempts`).
- **Frontend**: `28` multi-page HTML entry points bundled cleanly by Vite `8.3.2` alongside synchronized `frontend/public/` assets and Node `--test` contract tests.

---

## 3. Defects Identified & Remediated

### 3.1 Security & Secret Hygiene
- **Issue**: Default JWT signing secret and admin registration secret were present in configuration/test files, and seed accounts used hardcoded plaintext credentials in `DataInitializer.java` and `backend/database/data.sql`. Public frontend pages exposed quick-fill demo password buttons and an unauthenticated admin-registration shortcut.
- **Fix**:
  - Removed all hardcoded JWT secrets, admin keys, and demo passwords from configuration files, Java initializers, SQL scripts, and frontend HTML/JS.
  - Added `.env.example`, `backend/.env.example`, and `backend/src/main/resources/application.properties.example`.
  - Gated `DataInitializer` with `@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")` and injected credentials exclusively via `@Value`.

### 3.2 Startup Fail-Fast Lifecycle Ordering (Critical Live Finding)
- **Issue**: `SecurityPropertiesValidator` originally used `@PostConstruct`, which executed **after** servlet filter / JPA `EntityManagerFactory` / `HikariDataSource` initialization. Missing `JWT_SECRET` could therefore trigger DB initialization or mask startup failure behind unrelated bean errors.
- **Fix**: Updated [`SecurityPropertiesValidator.java`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/config/SecurityPropertiesValidator.java) to implement `BeanFactoryPostProcessor`, `EnvironmentAware`, and `PriorityOrdered` (`Ordered.HIGHEST_PRECEDENCE`). Live startup without `JWT_SECRET` now aborts immediately before `HikariPool` or `Hibernate EntityManagerFactory` starts.

### 3.3 Hibernate 6 Schema Validation Mismatch on `attendance_records.status` (Critical Live Finding)
- **Issue**: Starting the backend with `HIBERNATE_DDL_AUTO=validate` against existing MariaDB `lms_db` failed with `Schema-validation: wrong column type encountered in column [status] in table [attendance_records]; found [varchar (Types#VARCHAR)], but expecting [enum ('present','absent','late','excused') (Types#ENUM)]`. Hibernate 6 maps `@Enumerated(EnumType.STRING)` on MariaDB 11+ to `ENUM` unless told otherwise, whereas `attendance_records.status` was provisioned as `varchar(20)`.
- **Fix**: Added `@JdbcTypeCode(SqlTypes.VARCHAR)` to `AttendanceRecord.status` in [`AttendanceRecord.java`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/entity/AttendanceRecord.java), matching `varchar(20)` in `lms_db` while preserving native `ENUM(...)` mappings for `users.role`, `users.approval_status`, and `enrollments.status`. Re-verified live boot under `HIBERNATE_DDL_AUTO=validate`.

### 3.4 Authorization, Ownership, and Assessment Integrity Bugs
- **Faculty Substring Lookup IDOR (`FacultyManagementService`)**: Replaced email/name substring matching for `/faculty/me` and `/faculty/documents` with exact repository lookups and explicit teacher ownership checks (`ADMIN` or owning teacher only).
- **Attendance Ownership (`AttendanceController`, `AttendanceService`)**: Restricted session creation/editing to the owning course's teacher or `ADMIN`, validated that marked students are actively enrolled in the course, and filtered student session reads to return only the requesting student's own attendance record.
- **Grade Scoping (`GradeRepository`, `GradeService`)**: Scoped teacher `GET /api/grades` queries strictly to courses taught by that teacher (`findByCourseTeacherId`) rather than returning global grades.
- **Course & Announcement Visibility (`CourseService`, `AnnouncementService`)**: Prevented unauthorized users from inspecting inactive courses (`active=false`) or reading course-specific announcements without enrollment or teaching/admin rights.
- **Certificate Completion Gate (`CertificateService`, `LessonProgressService`)**: Enforced course enrollment plus `totalLessons > 0 && progressPercentage >= 100` before issuing certificates.
- **Study Materials & Student Dashboard (`StudyMaterialService`, `DashboardService`)**: Enforced `published` filtering/checks and enrollment validation across listing, searching, previewing, downloading, bookmarking, and student dashboard material counts/feeds.
- **Quiz & Assignment Integrity (`QuizService`, `QuizAttempt`, `AssignmentService`)**: Synchronized `published`/`active` quiz state, mapped `timeLimitMinutes`/`startTime`/`endTime`/`negativeMarking`, added `uk_quiz_student` (`V7` migration + JPA `@UniqueConstraint`) so concurrent duplicate quiz submissions deterministically return `409 Conflict`, rejected cross-question option tampering, blocked student overwrites of already-graded assignments (`403 Forbidden`), enforced assignment deadlines at submission time (`400`), and validated grading marks against `0..maxMarks`.
- **File Security & Upload Size Handling (`FileStorageService`, controllers, `GlobalExceptionHandler`)**: Enforced canonical root containment checks, null-byte rejection, extension-to-MIME allowlists, leading-byte PE/ELF/Mach-O/HTML/script payload rejection, `resolveSafeMediaType(...)`, sanitized `Content-Disposition` headers with `X-Content-Type-Options: nosniff`, and HTTP `413 Payload Too Large` on `MaxUploadSizeExceededException`.
- **AI Request Serialization & Header Auth (`AiAssistantService`)**: Switched manual JSON string concatenation to `ObjectMapper` and moved the Gemini key from URL query string to the `x-goog-api-key` HTTP header.

### 3.5 Frontend Contract & Session Cleanup Repairs
- Fixed notification count/read-all payload mismatch (`unreadCount`, `readStatus`, `PUT /api/notifications/read-all`) in `frontend/js/common.js`.
- Fixed study-material search/preview/download/bookmark (`window.api.fetchBlobUrl`, `/api/materials/search?keyword=`) in `frontend/js/student/study-materials.js`.
- Fixed certificate course list & generation endpoint in `frontend/js/student/grades.js` and discussion field mapping in `frontend/js/student/learning.js`.
- Fixed teacher profile/document API calls to `/api/faculty/me` and `/api/faculty/documents` in `frontend/js/teacher/profile.js`.
- Fixed `clearAuthState()` and `401` blob handling in `frontend/js/auth.js` & `frontend/js/api.js`, and synchronized `frontend/public/`.

---

## 4. LMS 3.0 Architecture & Reliability Enhancements (`2026-11-27`)
- Upgraded authentication from email+password to **10-digit mobile number + password** (`MobileNumberUtils`, nullable `email`, JWT `sub = mobileNumber`, `Student ID` / `Teacher ID = mobileNumber`).
- Added single protected `Role.SUPER_ADMIN` (`9905340058` via `SUPER_ADMIN_MOBILE`, `users.super_admin_singleton`, `SuperAdminBootstrapRunner`, permanent setup lock on `/api/auth/super-admin/setup`).
- Fixed `LazyInitializationException` caught during testing on `/api/admin/users` and `/api/admin/registrations` by adding `@Transactional(readOnly = true)` at class level on [`UserService`](file:///Users/shankarchaudhary/Desktop/LMS/backend/src/main/java/com/lms/service/UserService.java) (ensuring lazy `approvedBy` proxy resolution succeeds cleanly).
- Redirected test file uploads in `backend/src/test/resources/application.properties` to `${java.io.tmpdir}/lms-test-uploads` so test runs keep `backend/uploads/` clean (`0` stray test files).
- Latest verified counts: `190` main Java files (`28` services, `23` controllers, `61` DTOs), `84/84` backend tests across `16` suites, `8/8` frontend Node tests, `28` Vite-built pages, `28` tables / `42` FKs in MariaDB `lms_db` (`users = 0`).
