package com.g105.prms_backend.config;

import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration 
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService uds;
    private final JwtFilter jwtFilter;

    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins;

    public SecurityConfig(CustomUserDetailsService uds, JwtFilter jwtFilter) { 
        this.uds = uds; 
        this.jwtFilter = jwtFilter; 
    }

    @Bean 
    public PasswordEncoder passwordEncoder() { 
        return new BCryptPasswordEncoder(); 
    }

    @Bean 
    public DaoAuthenticationProvider authProvider() {
        // Đã sửa về dạng Constructor có tham số để fix hoàn toàn lỗi biên dịch
        DaoAuthenticationProvider p = new DaoAuthenticationProvider(uds); 
        p.setPasswordEncoder(passwordEncoder()); 
        return p;
    }

    @Bean 
    public AuthenticationManager authManager(AuthenticationConfiguration cfg) throws Exception { 
        return cfg.getAuthenticationManager(); 
    }

    @Bean 
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(c -> c.configurationSource(corsSource()))
            .csrf(c -> c.disable())
            .authenticationProvider(authProvider())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers("/error").permitAll() // Giữ cấu hình này để tránh chặn các phản hồi lỗi nội bộ
                .anyRequest().authenticated()
            )
            // Cấu hình này KHÔNG có httpBasic/formLogin nên Spring Security rơi về
            // Http403ForbiddenEntryPoint mặc định: request CHƯA đăng nhập cũng nhận 403.
            // Sai theo NFR-SEC01 (yêu cầu 302 hoặc 401), và làm hỏng cơ chế tự đăng xuất
            // của frontend — axiosClient chỉ xoá token và chuyển về /login khi thấy 401,
            // nên token hết hạn chỉ khiến thao tác lặng lẽ thất bại.
            .exceptionHandling(e -> e.authenticationEntryPoint(
                (req, res, ex) -> res.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
            
        return http.build();
    }

    @Bean 
    public CorsConfigurationSource corsSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(s -> s.trim()).filter(s -> !s.isEmpty()).toList()); 
        cfg.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("*")); 
        cfg.setAllowCredentials(true);
        
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource(); 
        src.registerCorsConfiguration("/**", cfg); 
        return src;
    }
}