package com.g105.prms_backend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.profile.ChangePasswordRequest;
import com.g105.prms_backend.model.dto.profile.ProfileDto;
import com.g105.prms_backend.model.dto.profile.UpdateProfileRequest;
import com.g105.prms_backend.service.ProfileService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Không @PreAuthorize theo role cụ thể — mọi role đã đăng nhập đều được xem/sửa
 * profile của chính mình.
 */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService svc;

    @GetMapping("/me")
    public ProfileDto getMyProfile() {
        return svc.getMyProfile();
    }

    @PutMapping("/me")
    public ProfileDto updateMyProfile(@Valid @RequestBody UpdateProfileRequest req) {
        return svc.updateMyProfile(req);
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        svc.changePassword(req);
        return ResponseEntity.ok().build();
    }
}
