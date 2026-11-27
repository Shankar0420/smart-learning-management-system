-- =============================================================================
-- Galgotias LMS 3.0 — Phase 8 Additive Database Migration
-- Mobile Number Primary Authentication, Protected Single SUPER_ADMIN (9905340058),
-- Student/Teacher Extended Onboarding, Approval Audit Metadata & Manual Recovery
-- Target Database: lms_db
-- =============================================================================

USE lms_db;

SET @dbname = CONVERT(DATABASE() USING utf8mb4) COLLATE utf8mb4_unicode_ci;

-- 1. Extend users.role enum to include SUPER_ADMIN first while preserving ADMIN, TEACHER, STUDENT
ALTER TABLE users
    MODIFY COLUMN role ENUM('SUPER_ADMIN','ADMIN','TEACHER','STUDENT') NOT NULL;

-- 2. Make email optional and nullable while keeping uniqueness for non-null emails
ALTER TABLE users
    MODIFY COLUMN email VARCHAR(255) NULL;

-- 3. Add mobile_number column (VARCHAR(10) NOT NULL UNIQUE) if not exists
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'mobile_number');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN mobile_number VARCHAR(10) NOT NULL AFTER name', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(INDEX_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'uk_users_mobile_number');
SET @sql = IF(@idx_exists = 0, 'ALTER TABLE users ADD CONSTRAINT uk_users_mobile_number UNIQUE (mobile_number)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4. Database-enforced singleton lock for SUPER_ADMIN (NULL for non-super-admins, 1 for SUPER_ADMIN)
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'super_admin_singleton');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN super_admin_singleton INT NULL AFTER role', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(INDEX_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'uk_users_super_admin_singleton');
SET @sql = IF(@idx_exists = 0, 'ALTER TABLE users ADD CONSTRAINT uk_users_super_admin_singleton UNIQUE (super_admin_singleton)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5. Student academic profile & centralized approval audit metadata columns
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'university');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN university VARCHAR(150) NULL AFTER department', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'course_name');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN course_name VARCHAR(100) NULL AFTER university', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'branch');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN branch VARCHAR(100) NULL AFTER course_name', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'semester');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN semester VARCHAR(30) NULL AFTER branch', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'section');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN section VARCHAR(20) NULL AFTER semester', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'academic_year');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN academic_year VARCHAR(30) NULL AFTER section', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'approved_at');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN approved_at DATETIME NULL AFTER approval_status', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'approved_by_id');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN approved_by_id BIGINT NULL AFTER approved_at', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @fk_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS WHERE CONVERT(CONSTRAINT_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(CONSTRAINT_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'fk_user_approved_by');
SET @sql = IF(@fk_exists = 0, 'ALTER TABLE users ADD CONSTRAINT fk_user_approved_by FOREIGN KEY (approved_by_id) REFERENCES users (id) ON DELETE SET NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'users' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'rejection_reason');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE users ADD COLUMN rejection_reason VARCHAR(500) NULL AFTER approved_by_id', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6. Hardened manual-verification password reset tokens (hashed token storage + approval status)
ALTER TABLE password_reset_tokens
    MODIFY COLUMN token VARCHAR(255) NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'token_hash');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN token_hash VARCHAR(64) NULL AFTER token', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(INDEX_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'uk_reset_token_hash');
SET @sql = IF(@idx_exists = 0, 'ALTER TABLE password_reset_tokens ADD CONSTRAINT uk_reset_token_hash UNIQUE (token_hash)', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'status');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT ''PENDING_VERIFICATION'' AFTER used', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'approved_by_id');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN approved_by_id BIGINT NULL AFTER status', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @fk_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS WHERE CONVERT(CONSTRAINT_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(CONSTRAINT_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'fk_reset_approved_by');
SET @sql = IF(@fk_exists = 0, 'ALTER TABLE password_reset_tokens ADD CONSTRAINT fk_reset_approved_by FOREIGN KEY (approved_by_id) REFERENCES users (id) ON DELETE SET NULL', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'approved_at');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN approved_at DATETIME NULL AFTER approved_by_id', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'rejection_reason');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN rejection_reason VARCHAR(500) NULL AFTER approved_at', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'password_reset_tokens' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'requested_ip');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE password_reset_tokens ADD COLUMN requested_ip VARCHAR(50) NULL AFTER rejection_reason', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 7. Audit log mobile actor tracking & optional user_email
ALTER TABLE audit_logs
    MODIFY COLUMN user_email VARCHAR(255) NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE CONVERT(TABLE_SCHEMA USING utf8mb4) COLLATE utf8mb4_unicode_ci = @dbname AND CONVERT(TABLE_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'audit_logs' AND CONVERT(COLUMN_NAME USING utf8mb4) COLLATE utf8mb4_unicode_ci = 'actor_mobile');
SET @sql = IF(@col_exists = 0, 'ALTER TABLE audit_logs ADD COLUMN actor_mobile VARCHAR(20) NULL AFTER user_email', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
