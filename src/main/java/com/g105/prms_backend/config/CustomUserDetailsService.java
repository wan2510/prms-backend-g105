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
        
        // Lấy role dạng PascalCase từ DB (Ví dụ: "ResourceManager", "ProjectManager")
        String dbRole = u.getRole(); 
        
        // ── CHUẨN HÓA ROLE SANG ĐỊNH DẠNG UPPER_SNAKE_CASE CỦA SPRING SECURITY ──
        String normalizedRole = switch (dbRole) {
            case "Admin"           -> "ADMIN";
            case "Director"        -> "DIRECTOR";
            case "ResourceManager" -> "RESOURCE_MANAGER";
            case "ProjectManager"  -> "PROJECT_MANAGER";
            case "TeamLead"        -> "TEAM_LEAD";
            case "StaffMember"     -> "STAFF_MEMBER";
            default                -> dbRole.toUpperCase(); // Phòng hờ các role khác
        };

        return User.withUsername(u.getUsername())
            .password(u.getPasswordHash())
            // Nạp quyền đã chuẩn hóa (Ví dụ: ROLE_RESOURCE_MANAGER) vào hệ thống
            .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + normalizedRole)))
            .build();
    }
}