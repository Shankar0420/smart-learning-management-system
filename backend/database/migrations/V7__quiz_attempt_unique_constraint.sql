-- =========================================================================
-- Phase 7 Migration: Enforce Single Quiz Attempt per Student Under Concurrency
-- Safe, non-destructive additive constraint migration for Galgotias LMS
-- =========================================================================

SET @dbname = DATABASE();
SET @idx_exists = (
    SELECT COUNT(*)
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = @dbname
      AND TABLE_NAME = 'quiz_attempts'
      AND INDEX_NAME = 'uk_quiz_student'
);

SET @sql = IF(
    @idx_exists = 0,
    'ALTER TABLE quiz_attempts ADD CONSTRAINT uk_quiz_student UNIQUE (quiz_id, student_id)',
    'SELECT 1'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
