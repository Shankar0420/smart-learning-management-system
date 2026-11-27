package com.lms.repository;

import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.util.MobileNumberUtils;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByMobileNumber(String mobileNumber);

    boolean existsByMobileNumber(String mobileNumber);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByEmployeeId(String employeeId);

    boolean existsByEmployeeId(String employeeId);

    Optional<User> findByProfessionalId(String professionalId);

    boolean existsByProfessionalId(String professionalId);

    Optional<User> findFirstByRole(Role role);

    List<User> findByRole(Role role);

    long countByRole(Role role);

    long countByRoleAndActiveTrue(Role role);

    List<User> findByRoleAndApprovalStatus(Role role, ApprovalStatus approvalStatus);

    List<User> findByApprovalStatus(ApprovalStatus approvalStatus);

    long countByRoleAndApprovalStatus(Role role, ApprovalStatus approvalStatus);

    long countByActive(boolean active);

    /**
     * Resolves an authenticated principal by normalized 10-digit mobile number (primary JWT subject & login ID),
     * with optional email fallback only for legacy programmatic service lookups.
     */
    default Optional<User> findByLoginIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String normalized = MobileNumberUtils.normalizeBestEffort(identifier);
        Optional<User> byMobile = findByMobileNumber(normalized);
        if (byMobile.isPresent()) {
            return byMobile;
        }
        if (identifier.contains("@")) {
            return findByEmail(identifier.trim().toLowerCase());
        }
        return Optional.empty();
    }

    @Query("SELECT u FROM User u WHERE " +
           "LOWER(u.name) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           "(u.mobileNumber IS NOT NULL AND u.mobileNumber LIKE CONCAT('%', :q, '%')) OR " +
           "(u.email IS NOT NULL AND LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.professionalId IS NOT NULL AND LOWER(u.professionalId) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.employeeId IS NOT NULL AND LOWER(u.employeeId) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.enrollmentNumber IS NOT NULL AND LOWER(u.enrollmentNumber) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.department IS NOT NULL AND LOWER(u.department) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.courseName IS NOT NULL AND LOWER(u.courseName) LIKE LOWER(CONCAT('%', :q, '%'))) OR " +
           "(u.branch IS NOT NULL AND LOWER(u.branch) LIKE LOWER(CONCAT('%', :q, '%')))")
    List<User> searchUsers(@Param("q") String query);
}
