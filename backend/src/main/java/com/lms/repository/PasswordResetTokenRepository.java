package com.lms.repository;

import com.lms.entity.PasswordResetToken;
import com.lms.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByToken(String token);
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
    List<PasswordResetToken> findAllByOrderByCreatedAtDesc();
    List<PasswordResetToken> findByStatusOrderByCreatedAtDesc(String status);
    long countByStatus(String status);
    void deleteByUser(User user);
}
