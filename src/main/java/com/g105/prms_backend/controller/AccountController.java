package com.g105.prms_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.admin.AccountDto;
import com.g105.prms_backend.model.dto.admin.UpdateAccountRequest;
import com.g105.prms_backend.service.AccountAdminService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * SCR-06/07 (UC-46, FT-61/62) — Admin quản lý tài khoản.
 * Lưu ý: KHÔNG có endpoint tạo tài khoản — theo FDS/WBS, SCR-06 chỉ R,
 * SCR-07 chỉ U; tài khoản được tạo qua luồng HR tạo staff (UC-01/UC-14).
 * Unlock giữ nguyên endpoint cũ: PATCH /api/auth/accounts/{id}/unlock.
 */
@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AccountController {

    private final AccountAdminService svc;

    @GetMapping
    public List<AccountDto> list() {
        return svc.list();
    }

    @PutMapping("/{id}")
    public AccountDto updateRole(@PathVariable Integer id,
                                 @Valid @RequestBody UpdateAccountRequest req) {
        return svc.updateRole(id, req);
    }

    @PatchMapping("/{id}/lock")
    public AccountDto lock(@PathVariable Integer id) {
        return svc.lock(id);
    }

    /** Trả temporaryPassword MỘT LẦN cho Admin (chưa có hạ tầng email). */
    @PatchMapping("/{id}/reset-password")
    public Map<String, String> resetPassword(@PathVariable Integer id) {
        return Map.of("temporaryPassword", svc.resetPassword(id));
    }

    @PatchMapping("/{id}/toggle-active")
    public AccountDto toggleActive(@PathVariable Integer id) {
        return svc.toggleActive(id);
    }
}
