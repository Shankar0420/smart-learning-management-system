-- =============================================================================
-- Galgotias LMS 3.0 — Read-Only Dry-Run Inventory & Reset Impact Preview
-- Executes zero writes; inspects current table counts and user breakdown.
-- =============================================================================

SELECT '=== DRY-RUN PRE-RESET INVENTORY (READ-ONLY) ===' AS info;

SELECT TABLE_NAME AS table_name,
       ENGINE AS engine,
       TABLE_ROWS AS approx_rows,
       AUTO_INCREMENT AS next_auto_increment
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE()
ORDER BY TABLE_NAME;

SELECT '=== EXACT ROW COUNTS TO BE CLEARED / RESET ===' AS info;

SELECT 'academic_calendar_events' AS table_name, 'DELETE' AS planned_action, COUNT(*) AS current_rows FROM academic_calendar_events
UNION ALL SELECT 'announcements', 'DELETE', COUNT(*) FROM announcements
UNION ALL SELECT 'assignment_submissions', 'DELETE', COUNT(*) FROM assignment_submissions
UNION ALL SELECT 'assignments', 'DELETE', COUNT(*) FROM assignments
UNION ALL SELECT 'attendance_records', 'DELETE', COUNT(*) FROM attendance_records
UNION ALL SELECT 'attendance_sessions', 'DELETE', COUNT(*) FROM attendance_sessions
UNION ALL SELECT 'audit_logs', 'DELETE', COUNT(*) FROM audit_logs
UNION ALL SELECT 'certificates', 'DELETE', COUNT(*) FROM certificates
UNION ALL SELECT 'courses', 'DELETE', COUNT(*) FROM courses
UNION ALL SELECT 'discussion_replies', 'DELETE', COUNT(*) FROM discussion_replies
UNION ALL SELECT 'discussion_threads', 'DELETE', COUNT(*) FROM discussion_threads
UNION ALL SELECT 'enrollments', 'DELETE', COUNT(*) FROM enrollments
UNION ALL SELECT 'faculty_documents', 'DELETE', COUNT(*) FROM faculty_documents
UNION ALL SELECT 'grades', 'DELETE', COUNT(*) FROM grades
UNION ALL SELECT 'id_sequences', 'UPDATE current_val=0', COUNT(*) FROM id_sequences
UNION ALL SELECT 'lesson_progress', 'DELETE', COUNT(*) FROM lesson_progress
UNION ALL SELECT 'lessons', 'DELETE', COUNT(*) FROM lessons
UNION ALL SELECT 'modules', 'DELETE', COUNT(*) FROM modules
UNION ALL SELECT 'notifications', 'DELETE', COUNT(*) FROM notifications
UNION ALL SELECT 'password_reset_tokens', 'DELETE', COUNT(*) FROM password_reset_tokens
UNION ALL SELECT 'quiz_attempts', 'DELETE', COUNT(*) FROM quiz_attempts
UNION ALL SELECT 'quiz_options', 'DELETE', COUNT(*) FROM quiz_options
UNION ALL SELECT 'quiz_questions', 'DELETE', COUNT(*) FROM quiz_questions
UNION ALL SELECT 'quizzes', 'DELETE', COUNT(*) FROM quizzes
UNION ALL SELECT 'revoked_tokens', 'DELETE', COUNT(*) FROM revoked_tokens
UNION ALL SELECT 'study_material_bookmarks', 'DELETE', COUNT(*) FROM study_material_bookmarks
UNION ALL SELECT 'study_materials', 'DELETE', COUNT(*) FROM study_materials
UNION ALL SELECT 'users', 'DELETE', COUNT(*) FROM users;

SELECT '=== USER ACCOUNTS AFFECTED BY ROLE & APPROVAL STATUS ===' AS info;

SELECT role, approval_status, active, COUNT(*) AS user_count
FROM users
GROUP BY role, approval_status, active
ORDER BY role, approval_status;
