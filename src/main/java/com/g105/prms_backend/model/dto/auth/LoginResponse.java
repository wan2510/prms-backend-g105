package com.g105.prms_backend.model.dto.auth;

import lombok.Builder;
import lombok.Data;

@Data @Builder
public class LoginResponse {
    String token;
    String role;
    String fullName;
    String userId;
    String staffId;
    String avatar;
}