-- =========================================================================
-- Phase 6 Migration: Server-Side JWT Revocation & Security Hardening
-- Safe, non-destructive additive migration for Galgotias LMS (lms_db)
-- =========================================================================

CREATE TABLE IF NOT EXISTS revoked_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    token_id VARCHAR(100) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    expires_at DATETIME NOT NULL,
    revoked_at DATETIME NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_revoked_tokens_token_id UNIQUE (token_id),
    CONSTRAINT uk_revoked_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_revoked_token_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_revoked_tokens_token_id (token_id),
    INDEX idx_revoked_tokens_token_hash (token_hash),
    INDEX idx_revoked_tokens_expires_at (expires_at),
    INDEX idx_revoked_tokens_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
