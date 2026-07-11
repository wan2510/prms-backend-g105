package com.g105.prms_backend.controller;
import java.util.UUID;

import com.g105.prms_backend.model.dto.auth.*;
import com.g105.prms_backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/auth") @RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    // BUG-003 / FDS SCR-04 "Account Manager": Admin manually unlocks a LOCKED account.
    @PatchMapping("/accounts/{userId}/unlock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> unlockAccount(@PathVariable UUID userId) {
        authService.unlockAccount(userId);
        return ResponseEntity.noContent().build();
    }
}
