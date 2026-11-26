package com.lms.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Persistent server-side store for revoked JWT tokens.
 * Tracks individual tokens by unique JTI claim and SHA-256 token hash
 * so logged-out tokens remain invalid across server restarts until expiry.
 */
@Entity
@Table(name = "revoked_tokens", indexes = {
        @Index(name = "idx_revoked_tokens_token_id", columnList = "token_id"),
        @Index(name = "idx_revoked_tokens_token_hash", columnList = "token_hash"),
        @Index(name = "idx_revoked_tokens_expires_at", columnList = "expires_at"),
        @Index(name = "idx_revoked_tokens_user_id", columnList = "user_id")
})
public class RevokedToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_id", nullable = false, unique = true, length = 100)
    private String tokenId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at", nullable = false)
    private LocalDateTime revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public RevokedToken() {
    }

    public RevokedToken(String tokenId, String tokenHash, Long userId, LocalDateTime expiresAt, LocalDateTime revokedAt) {
        this.tokenId = tokenId;
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.expiresAt = expiresAt;
        this.revokedAt = revokedAt;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.revokedAt == null) {
            this.revokedAt = now;
        }
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getTokenId() {
        return tokenId;
    }

    public void setTokenId(String tokenId) {
        this.tokenId = tokenId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public LocalDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(LocalDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
