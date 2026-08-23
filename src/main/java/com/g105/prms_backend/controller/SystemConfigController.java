package com.g105.prms_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.admin.EffortSettingsDto;
import com.g105.prms_backend.model.dto.admin.SaveEffortSettingsRequest;
import com.g105.prms_backend.model.dto.admin.SaveSystemConfigRequest;
import com.g105.prms_backend.model.dto.admin.SystemConfigDto;
import com.g105.prms_backend.model.dto.admin.TestConnectionRequest;
import com.g105.prms_backend.service.EffortSettingsService;
import com.g105.prms_backend.service.SystemConfigService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * SCR-53 (UC-30/UC-47, FT-32/33/63) — Admin cấu hình Azure DevOps + giám sát sync.
 * PAT không bao giờ được trả plaintext trong bất kỳ response nào.
 */
@RestController
@RequestMapping("/api/admin/system-config")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class SystemConfigController {

    private final SystemConfigService svc;
    private final EffortSettingsService effortSettings;

    @GetMapping
    public SystemConfigDto get() {
        return svc.get();
    }

    @PutMapping
    public SystemConfigDto save(@Valid @RequestBody SaveSystemConfigRequest req) {
        return svc.save(req);
    }

    // ── Tham số mô hình tính effort ─────────────────────────────────────
    // Tách khỏi cặp GET/PUT phía trên: khối Azure bắt buộc phải có organization,
    // gộp chung sẽ thành ra muốn đổi số giờ chuẩn lại phải khai báo cả tích hợp
    // Azure — hai việc không liên quan gì nhau.

    /** Ba tham số đang hiệu lực, kèm giá trị mặc định để ADMIN biết mình lệch đâu. */
    @GetMapping("/effort")
    public EffortSettingsDto effortSettings() {
        return effortSettings.current();
    }

    /**
     * Đổi số giờ chuẩn một ngày công, ngưỡng quá tải và độ dài cửa sổ lập kế hoạch.
     * Có hiệu lực ngay, không cần khởi động lại máy chủ.
     */
    @PutMapping("/effort")
    public EffortSettingsDto saveEffortSettings(@Valid @RequestBody SaveEffortSettingsRequest req) {
        return effortSettings.save(req);
    }

    /** Test credential trên form (chưa lưu); body rỗng → test config hiệu lực. */
    @PostMapping("/test")
    public Map<String, Object> test(@RequestBody(required = false) TestConnectionRequest req) {
        return svc.testConnection(req);
    }

    /** Manual Sync — kéo work item cho mọi project đã liên kết Azure. */
    @PostMapping("/sync")
    public SystemConfigDto sync() {
        return svc.manualSync();
    }

    @GetMapping("/synced-items")
    public List<Map<String, Object>> syncedItems() {
        return svc.syncedItems();
    }

    @GetMapping("/project-mappings")
    public List<Map<String, Object>> projectMappings() {
        return svc.projectMappings();
    }
}
