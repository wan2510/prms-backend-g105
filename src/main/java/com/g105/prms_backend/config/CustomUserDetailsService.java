package com.g105.prms_backend.config;

import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.repository.UserAccountRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserAccountRepository repo;

    public CustomUserDetailsService(UserAccountRepository repo) {
        this.repo = repo;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        var u = repo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        // DB-SYNC: role is now a dictionary FK (account.role_id -> role.code) instead of a
        // free string; role.code is stored directly in the FE-facing format (ADMIN, HR, ...),
        // so no PascalCase<->UPPER_SNAKE translation is needed anymore.
        String normalizedRole = u.getRole().getCode().toUpperCase();

        // account.status DB values: ACTIVE / LOCKED / DISABLED / PENDING_ACTIVATION
        boolean locked = "LOCKED".equals(u.getStatus());
        boolean enabled = "ACTIVE".equals(u.getStatus()) || locked;

        return User.withUsername(u.getUsername())
            .password(u.getPasswordHash())
            .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + normalizedRole)))
            .disabled(!enabled)
            .accountLocked(locked)
            .build();
    }
}
