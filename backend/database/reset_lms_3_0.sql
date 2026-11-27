-- =============================================================================
-- Galgotias LMS 3.0 — Ordered Transactional Fresh Data Reset Script
-- Target Database: lms_db (28 tables preserved; zero DDL/DROP/TRUNCATE)
--
-- SAFETY RULES:
--   1. Preserves database, all 28 table schemas, constraints, indexes, and
--      backend/database/migrations/ history.
--   2. Respects all 40 foreign keys in strict child-to-parent topological order
--      (FOREIGN_KEY_CHECKS stays ON = 1).
--   3. Executes within START TRANSACTION ... COMMIT using ordered DELETEs.
--   4. Resets id_sequences reference counters to 0 without deleting keys.
--   5. Must NOT be executed automatically during application startup; run only
--      after verified external backup and explicit administrator confirmation.
-- =============================================================================

USE lms_db;

SET @prev_safe_updates := @@SESSION.sql_safe_updates;
SET SESSION sql_safe_updates = 0;

START TRANSACTION;

-- 1. Course materials & bookmarks
DELETE FROM study_material_bookmarks;
DELETE FROM study_materials;

-- 2. Course discussions
DELETE FROM discussion_replies;
DELETE FROM discussion_threads;

-- 3. Completion certificates
DELETE FROM certificates;

-- 4. Attendance records & sessions
DELETE FROM attendance_records;
DELETE FROM attendance_sessions;

-- 5. Assignments & submissions
DELETE FROM assignment_submissions;
DELETE FROM assignments;

-- 6. Quizzes, attempts, options & questions
DELETE FROM quiz_attempts;
DELETE FROM quiz_options;
DELETE FROM quiz_questions;
DELETE FROM quizzes;

-- 7. Lesson progress, lessons & modules
DELETE FROM lesson_progress;
DELETE FROM lessons;
DELETE FROM modules;

-- 8. Enrollments, grades, announcements & academic calendar events
DELETE FROM enrollments;
DELETE FROM grades;
DELETE FROM announcements;
DELETE FROM academic_calendar_events;

-- 9. Courses (fk_course_teacher REFERENCES users(id) ON DELETE RESTRICT)
DELETE FROM courses;

-- 10. User-owned artifacts, security logs & revoked/reset tokens
DELETE FROM faculty_documents;
DELETE FROM notifications;
DELETE FROM password_reset_tokens;
DELETE FROM revoked_tokens;
DELETE FROM audit_logs;

-- 11. All old user accounts (ADMIN, TEACHER, STUDENT)
DELETE FROM users;

-- 12. Reset atomic ID reference sequence counters to 0 (preserving keys)
UPDATE id_sequences
   SET current_val = 0,
       updated_at = NOW();

COMMIT;

SET SESSION sql_safe_updates = @prev_safe_updates;
