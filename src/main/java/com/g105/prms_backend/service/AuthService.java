package com.g105.prms_backend.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.config.JwtUtil;
import com.g105.prms_backend.dto.auth.LoginRequest;
import com.g105.prms_backend.dto.auth.LoginResponse;
import com.g105.prms_backend.entity.User;
import com.g105.prms_backend.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public LoginResponse login(LoginRequest request) {
    User user = userRepository.findByUsername(request.getUsername())
            .orElseThrow(() -> new RuntimeException("Tên đăng nhập hoặc mật khẩu không đúng"));

    if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
        throw new RuntimeException("Tên đăng nhập hoặc mật khẩu không đúng");
    }

    if (!user.isActive()) {
        throw new RuntimeException("Tài khoản đã bị vô hiệu hóa");
    }

    String token = jwtUtil.generateToken(user.getUsername(), user.getRole().name());

    return LoginResponse.builder()
            .token(token)
            .username(user.getUsername())
            .fullName(user.getFullName())
            .email(user.getEmail())
            .role(user.getRole().name())
            .build();
}
}
