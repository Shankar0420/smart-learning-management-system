package com.lms.service;

import com.lms.entity.RevokedToken;
import com.lms.repository.RevokedTokenRepository;
import com.lms.security.JwtUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Manages server-side JWT revocation persistence and lookup.
 */
@Service
public class TokenRevocationService {

    private final RevokedTokenRepository revokedTokenRepository;

    public TokenRevocationService(RevokedTokenRepository revokedTokenRepository) {
        this.revokedTokenRepository = revokedTokenRepository;
    }

    /**
     * Persists a revoked token entry in the database using both its JTI and SHA-256 hash.
     */
    @Transactional
    public void revokeToken(Long userId, String tokenId, String rawToken, LocalDateTime expiresAt) {
        if (rawToken == null || rawToken.isBlank() || tokenId == null || tokenId.isBlank()) {
            return;
        }
        String tokenHash = JwtUtils.sha256Hex(rawToken);
        if (revokedTokenRepository.existsByTokenId(tokenId) || revokedTokenRepository.existsByTokenHash(tokenHash)) {
            return;
        }
        LocalDateTime effectiveExpiry = expiresAt != null ? expiresAt : LocalDateTime.now().plusDays(1);
        RevokedToken revokedToken = new RevokedToken(
                tokenId,
                tokenHash,
                userId,
                effectiveExpiry,
                LocalDateTime.now()
        );
        revokedTokenRepository.save(revokedToken);
    }

    /**
     * Checks if a JWT token is already revoked by either JTI or SHA-256 token hash.
     */
    @Transactional(readOnly = true)
    public boolean isTokenRevoked(String tokenId, String rawToken) {
        if (tokenId != null && !tokenId.isBlank() && revokedTokenRepository.existsByTokenId(tokenId)) {
            return true;
        }
        if (rawToken != null && !rawToken.isBlank()) {
            String tokenHash = JwtUtils.sha256Hex(rawToken);
            return revokedTokenRepository.existsByTokenHash(tokenHash);
        }
        return false;
    }

    /**
     * Cleans up expired revoked token entries to prevent unbounded table growth.
     */
    @Transactional
    public void purgeExpiredTokens() {
        revokedTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
    }
}
