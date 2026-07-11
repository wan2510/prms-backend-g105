package com.g105.prms_backend.config;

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

    // BUG-033: was hardcoded to "http://localhost:5173" with no way to configure a
    // production origin. Now externalized, comma-separated, defaulting to the current
    // dev value so local development behavior is unchanged.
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
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
            
        return http.build();
    }

    @Bean 
    public CorsConfigurationSource corsSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList()); 
        cfg.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("*")); 
        cfg.setAllowCredentials(true);
        
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource(); 
        src.registerCorsConfiguration("/**", cfg); 
        return src;
    }
}