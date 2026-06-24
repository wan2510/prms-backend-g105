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
    public CustomUserDetailsService(UserAccountRepository repo) { this.repo = repo; }
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        var u = repo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        return User.withUsername(u.getUsername())
            .password(u.getPasswordHash())
            .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole())))
            .build();
    }
}
