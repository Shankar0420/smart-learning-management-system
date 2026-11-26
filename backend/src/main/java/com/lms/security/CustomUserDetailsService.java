package com.lms.security;

import com.lms.entity.ApprovalStatus;
import com.lms.entity.User;
import com.lms.repository.UserRepository;
import com.lms.service.TokenRevocationService;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final TokenRevocationService tokenRevocationService;

    public CustomUserDetailsService(UserRepository userRepository,
                                    TokenRevocationService tokenRevocationService) {
        this.userRepository = userRepository;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        if (!user.isActive() || user.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new UsernameNotFoundException("User account is not active or approved: " + email);
        }

        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }

    /**
     * Checks if a token is revoked by verifying both persistent server-side token revocation
     * (JTI / token hash) and user account active/approved status and token version.
     */
    public boolean isTokenRevoked(String email, Integer tokenVersion) {
        return isTokenRevoked(email, tokenVersion, null, null);
    }

    public boolean isTokenRevoked(String email, Integer tokenVersion, String tokenId, String rawToken) {
        if ((tokenId != null || rawToken != null) && tokenRevocationService.isTokenRevoked(tokenId, rawToken)) {
            return true;
        }
        return userRepository.findByEmail(email)
                .map(user -> !user.isActive()
                        || user.getApprovalStatus() != ApprovalStatus.APPROVED
                        || tokenVersion == null
                        || tokenVersion != user.getTokenVersion())
                .orElse(true);
    }
}
