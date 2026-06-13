package com.g105.prms_backend.dto.auth;

import lombok.Builder;
import lombok.Data;

@Data @Builder
public class LoginResponse {
    private String token;
    private String username;
    private String fullName;
    private String email;
    private String role;
}