package com.lms.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtUtils {

    private static final long MAX_REMEMBER_ME_MS = 7L * 24 * 60 * 60 * 1000L;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long jwtExpirationMs;

    @Value("${app.jwt.issuer:galgotias-lms}")
    private String jwtIssuer;

    private SecretKey getSigningKey() {
        String effectiveSecret = jwtSecret != null ? jwtSecret.trim() : "";
        return Keys.hmacShaKeyFor(effectiveSecret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(String subject, String role) {
        return generateToken(subject, role, 1, false);
    }

    public String generateToken(String subject, String role, int tokenVersion) {
        return generateToken(subject, role, tokenVersion, false);
    }

    public String generateToken(String subject, String role, int tokenVersion, boolean rememberMe) {
        Date now = new Date();
        long ttl = rememberMe ? Math.max(jwtExpirationMs, MAX_REMEMBER_ME_MS) : jwtExpirationMs;
        Date expiryDate = new Date(now.getTime() + ttl);
        String tokenId = UUID.randomUUID().toString();

        return Jwts.builder()
                .id(tokenId)
                .issuer(jwtIssuer)
                .subject(subject)
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    public Claims parseClaimsIfValid(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .requireIssuer(jwtIssuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            if (claims.getSubject() == null || claims.getSubject().isBlank()
                    || claims.getId() == null || claims.getId().isBlank()) {
                return null;
            }
            return claims;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public String getSubjectFromToken(String token) {
        Claims claims = parseClaimsIfValid(token);
        if (claims == null) {
            throw new JwtException("Invalid JWT token");
        }
        return claims.getSubject();
    }

    public String getEmailFromToken(String token) {
        return getSubjectFromToken(token);
    }

    public String getTokenIdFromToken(String token) {
        Claims claims = parseClaimsIfValid(token);
        return claims != null ? claims.getId() : null;
    }

    public Integer getTokenVersionFromToken(String token) {
        Claims claims = parseClaimsIfValid(token);
        if (claims == null) {
            return null;
        }
        Object v = claims.get("tokenVersion");
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        return null;
    }

    public LocalDateTime getExpirationFromToken(String token) {
        Claims claims = parseClaimsIfValid(token);
        if (claims == null || claims.getExpiration() == null) {
            return null;
        }
        return LocalDateTime.ofInstant(claims.getExpiration().toInstant(), ZoneId.systemDefault());
    }

    public boolean validateToken(String token) {
        return parseClaimsIfValid(token) != null;
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) {
                    hex.append('0');
                }
                hex.append(h);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
