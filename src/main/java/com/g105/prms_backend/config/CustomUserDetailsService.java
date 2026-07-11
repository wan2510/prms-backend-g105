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
        
        // Lấy role dạng PascalCase từ DB 
        String dbRole = u.getRole(); 
        
        // ── CHUẨN HÓA ROLE SANG ĐỊNH DẠNG UPPER_SNAKE_CASE CỦA SPRING SECURITY ──
        String normalizedRole = switch (dbRole) {
            case "Admin"           -> "ADMIN";
            case "Director"        -> "DIRECTOR";
            case "ResourceManager" -> "RESOURCE_MANAGER";
            case "ProjectManager"  -> "PROJECT_MANAGER";
            case "TeamLead"        -> "TEAM_LEAD";
            case "StaffMember"     -> "STAFF"; // đồng bộ với AuthService.login() (feRole) và FE (constants.js)
            default                -> dbRole.toUpperCase(); // Phòng hờ các role khác
        };

        // BUG-007: reflect the account's CURRENT status on every load (JwtFilter reloads this
        // per request), so a locked/disabled account loses access immediately instead of only
        // at the next login. "Active" is the only status allowed to authenticate; "Locked"
        // is enabled-but-locked (distinct message via accountNonLocked=false); anything else
        // (Disabled, PendingActivation, unknown) is treated as disabled.
        boolean locked = "Locked".equals(u.getStatus());
        boolean enabled = "Active".equals(u.getStatus()) || locked;

        return User.withUsername(u.getUsername())
            .password(u.getPasswordHash())
            // Nạp quyền đã chuẩn hóa vào hệ thống
            .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + normalizedRole)))
            .disabled(!enabled)
            .accountLocked(locked)
            .build();
    }
}