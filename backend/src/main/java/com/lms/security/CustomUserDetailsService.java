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
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        User user = userRepository.findByLoginIdentifier(identifier)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with mobile number: " + identifier));

        if (!user.isActive() || user.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new UsernameNotFoundException("User account is not active or approved: " + identifier);
        }

        return new org.springframework.security.core.userdetails.User(
                user.getMobileNumber(),
                user.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }

    public boolean isTokenRevoked(String identifier, Integer tokenVersion) {
        return isTokenRevoked(identifier, tokenVersion, null, null);
    }

    public boolean isTokenRevoked(String identifier, Integer tokenVersion, String tokenId, String rawToken) {
        if ((tokenId != null || rawToken != null) && tokenRevocationService.isTokenRevoked(tokenId, rawToken)) {
            return true;
        }
        return userRepository.findByLoginIdentifier(identifier)
                .map(user -> !user.isActive()
                        || user.getApprovalStatus() != ApprovalStatus.APPROVED
                        || tokenVersion == null
                        || tokenVersion != user.getTokenVersion())
                .orElse(true);
    }
}
