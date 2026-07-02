package com.g105.prms_backend.service;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.config.JwtUtil;
import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.auth.LoginRequest;
import com.g105.prms_backend.model.dto.auth.LoginResponse;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;
@Service @RequiredArgsConstructor
public class AuthService {
    private final UserAccountRepository repo;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;
    public LoginResponse login(LoginRequest req) {
        var user = repo.findByUsernameAndDeletedFalse(req.getUsername())
            .orElseThrow(() -> new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED));

        System.out.println(">>> passwordHash from DB: " + user.getPasswordHash());
        System.out.println(">>> password from request: " + req.getPassword());
        if (!encoder.matches(req.getPassword(), user.getPasswordHash()))
            throw new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED);
        if (!"Active".equals(user.getStatus()))
            throw new AppException("Tài khoản chưa kích hoạt hoặc bị khoá", HttpStatus.FORBIDDEN);
        var staff = user.getStaff();
        String fullName = staff != null ? staff.getFullName() : user.getUsername();
        String staffId  = staff != null ? staff.getStaffId().toString() : "";
        String feRole = switch (user.getRole()) {
            case "Admin"           -> "ADMIN";
            case "Director"        -> "DIRECTOR";
            case "ResourceManager" -> "RESOURCE_MANAGER";
            case "ProjectManager"  -> "PROJECT_MANAGER";
            case "TeamLead"        -> "TEAM_LEAD";
            case "StaffMember"     -> "STAFF";
            default                -> user.getRole().toUpperCase();
        };
        String token = jwt.generateToken(user.getUsername(), feRole, staffId, fullName);
        String initials = fullName.isBlank() ? "?" : String.valueOf(fullName.charAt(0)).toUpperCase();
        return LoginResponse.builder()
            .token(token).role(feRole).fullName(fullName)
            .userId(user.getUserId().toString()).staffId(staffId).avatar(initials).build();
    }
}
