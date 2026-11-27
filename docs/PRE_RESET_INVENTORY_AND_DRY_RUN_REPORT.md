# Galgotias LMS 3.0 — Pre-Reset Database Inventory & Dry-Run Report

**Generated At**: 2026-11-27T08:28:04+05:30  
**Target Database**: `lms_db` (InnoDB, server version `26.7.0`, `127.0.0.1:3306`)  
**Status**: Authorized transactional reset and V8 migration **EXECUTED & VERIFIED** (`2026-11-27`). Live `lms_db` holds `0` users and `28` intact tables (`42` foreign keys), ready for manual Super Admin setup.

---

## 1. Backup Verification Summary

### Existing Repository Backups (`backend/database/`)
All existing dumps predate the full `V5`–`V7` 28-table schema and recent November 26 data:
1. `backend/database/local_lms_db_backup.sql` — 30 KB, `13` `CREATE TABLE` statements, `13` `INSERT INTO` blocks (`Dump completed on 2026-11-07 18:29:13`)
2. `backend/database/backup_pre_master_enhancement_20261111.sql` — 36 KB, `16` `CREATE TABLE` statements, `14` `INSERT INTO` blocks (`Dump completed on 2026-11-11 20:58:44`)
3. `backend/database/backup_pre_master_upgrade_20261113.sql` — 41 KB, `20` `CREATE TABLE` statements, `16` `INSERT INTO` blocks (`Dump completed on 2026-11-13 11:16:51`)

### New Full Pre-Reset External Backup
- **SQL Dump Path**: `backups/pre_reset_lms_db_20261127.sql` (outside `backend/database/` and gitignored via `.gitignore`)
- **Size**: `54K` (`28` `CREATE TABLE` statements, `--single-transaction --routines --triggers --events --hex-blob --set-gtid-purged=OFF`)
- **SHA-256**: `2371a500a26ba25eb92889df4707a6bf1a5cfc480767ea427c76a620b10c65e2`
- **Restore Verification**: Test-restored into disposable `lms_db_backup_verify`; confirmed all `28` tables and identical row counts loaded cleanly (`DROP DATABASE lms_db_backup_verify` run after test).
- **Uploads Archive Path**: `backups/pre_reset_uploads_20261127/` (`21` files across `faculty-docs/` [4], `materials/` [15], `submissions/` [2], `84K` total).

---

## 2. Migration & Schema Metadata Inventory

- **Flyway Table**: No `flyway_schema_history` table exists in `lms_db`; SQL migration history is maintained in `backend/database/migrations/V2`–`V7` alongside `backend/database/schema.sql` (`backend/pom.xml` uses Hibernate ORM directly without `flyway-core`).
- **Views / Triggers / Routines / Events**: `0` views, `0` triggers, `0` stored routines, `0` scheduled events.
- **Preserved Artifacts**: `lms_db` database, all `28` InnoDB table definitions, all `40` foreign key constraints (`38` `ON DELETE CASCADE`, `1` `ON DELETE RESTRICT` on `courses.teacher_id`, `1` `ON DELETE SET NULL` on `audit_logs.user_id`), and `backend/database/migrations/`.

---

## 3. Pre-Reset Table Inventory & Planned DELETE Order

| Delete Order | Table Name | Planned Action | Current Rows | Dependent Foreign Keys (`REFERENCED_TABLE_NAME`) |
| --- | --- | --- | ---: | --- |
| 1 | `study_material_bookmarks` | `DELETE` | 0 | `study_materials(id)`, `users(id)` |
| 2 | `study_materials` | `DELETE` | 0 | `courses(id)`, `users(id)` |
| 3 | `discussion_replies` | `DELETE` | 0 | `discussion_threads(id)`, `users(id)` |
| 4 | `discussion_threads` | `DELETE` | 0 | `courses(id)`, `users(id)` |
| 5 | `certificates` | `DELETE` | 0 | `courses(id)`, `users(id)` |
| 6 | `attendance_records` | `DELETE` | 0 | `attendance_sessions(id)`, `users(id)` |
| 7 | `attendance_sessions` | `DELETE` | 0 | `courses(id)`, `users(id)` |
| 8 | `assignment_submissions` | `DELETE` | 4 | `assignments(id)`, `users(id)` |
| 9 | `assignments` | `DELETE` | 5 | `courses(id)` |
| 10 | `quiz_attempts` | `DELETE` | 4 | `quizzes(id)`, `users(id)` |
| 11 | `quiz_options` | `DELETE` | 23 | `quiz_questions(id)` |
| 12 | `quiz_questions` | `DELETE` | 6 | `quizzes(id)` |
| 13 | `quizzes` | `DELETE` | 5 | `courses(id)` |
| 14 | `lesson_progress` | `DELETE` | 1 | `lessons(id)`, `users(id)` |
| 15 | `lessons` | `DELETE` | 8 | `modules(id)` |
| 16 | `modules` | `DELETE` | 8 | `courses(id)` |
| 17 | `enrollments` | `DELETE` | 1 | `courses(id)`, `users(id)` |
| 18 | `grades` | `DELETE` | 4 | `courses(id)`, `users(id)` |
| 19 | `announcements` | `DELETE` | 1 | `courses(id)`, `users(id)` |
| 20 | `academic_calendar_events` | `DELETE` | 0 | `courses(id)`, `users(id)` |
| 21 | `courses` | `DELETE` | 8 | `users(id)` (`ON DELETE RESTRICT`) |
| 22 | `faculty_documents` | `DELETE` | 0 | `users(id)` |
| 23 | `notifications` | `DELETE` | 0 | `users(id)` |
| 24 | `password_reset_tokens` | `DELETE` | 0 | `users(id)` |
| 25 | `revoked_tokens` | `DELETE` | 2 | `users(id)` |
| 26 | `audit_logs` | `DELETE` | 1 | `users(id)` (`ON DELETE SET NULL`) |
| 27 | `users` | `DELETE` | 39 | Root account table (`role`: 14 `ADMIN`, 18 `TEACHER`, 7 `STUDENT`) |
| 28 | `id_sequences` | `UPDATE current_val=0` | 2 | Reference counter keys `STU_2026` (3 -> 0), `TEA_2026` (2 -> 0) |

### Existing User Breakdown (`39` rows in `users`)
| Role | Approval Status | Active | Count |
| --- | --- | --- | ---: |
| `ADMIN` | `APPROVED` | `1` | 14 |
| `TEACHER` | `APPROVED` | `1` | 6 |
| `TEACHER` | `PENDING` | `0` | 7 |
| `TEACHER` | `REJECTED` | `0` | 5 |
| `STUDENT` | `APPROVED` | `1` | 7 |

---

## 4. Dry-Run Verification Results

- **Read-only dry-run script**: `backend/database/reset_lms_3_0_dry_run.sql` executed against live `lms_db` cleanly.
  - `backend/database/reset_lms_3_0.sql` was verified first on restored clone `lms_db_backup_verify` with `FOREIGN_KEY_CHECKS = 1`.

---

## 5. Post-Reset Execution & Verification (`2026-11-27`)

After confirming backup SHA-256 (`2371a500a26ba25eb92889df4707a6bf1a5cfc480767ea427c76a620b10c65e2`), upload archive count (`21` files in `backups/pre_reset_uploads_20261127/`), and target DB `lms_db`:
1. Executed [`reset_lms_3_0.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/reset_lms_3_0.sql) transactionally against `lms_db` with `FOREIGN_KEY_CHECKS = 1`.
2. Cleaned all `21` legacy files from `backend/uploads/` while preserving subdirectories (`assignments/`, `faculty-docs/`, `materials/`, `submissions/`); also configured `file.upload-dir=${java.io.tmpdir}/lms-test-uploads` in `backend/src/test/resources/application.properties` so tests leave `0` files in `backend/uploads/`.
3. Applied [`V8__lms_3_0_mobile_auth_and_super_admin.sql`](file:///Users/shankarchaudhary/Desktop/LMS/backend/database/migrations/V8__lms_3_0_mobile_auth_and_super_admin.sql) to `lms_db`.
4. Verified via exact `SELECT COUNT(*)` across every table in `lms_db`:
   - `28` tables present, `42` foreign keys (`@@FOREIGN_KEY_CHECKS = 1`).
   - All `27` data/user tables = exact **`0` rows** (`users = 0`, zero pre-created Super Admin).
   - `id_sequences` = `2` rows (`STU_2026 = 0`, `TEA_2026 = 0`).
   - Packaged Spring Boot JAR started with `HIBERNATE_DDL_AUTO=validate` against `lms_db`: `/api/health` -> `200 UP`, `/api/auth/super-admin/status` -> `{"initialized": false}`.
