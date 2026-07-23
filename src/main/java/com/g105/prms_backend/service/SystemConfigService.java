package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.model.dto.admin.SaveSystemConfigRequest;
import com.g105.prms_backend.model.dto.admin.SystemConfigDto;
import com.g105.prms_backend.model.dto.admin.TestConnectionRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.SystemConfig;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.SystemConfigRepository;
import com.g105.prms_backend.repository.TaskRepository;

import lombok.RequiredArgsConstructor;

/**
 * SCR-53 (UC-30/UC-47, FT-32/33/63) — Admin cấu hình tích hợp Azure DevOps
 * và giám sát đồng bộ. PAT không bao giờ trả plaintext ra API (chỉ mask).
 */
@Service
@RequiredArgsConstructor
public class SystemConfigService {

    private final SystemConfigRepository configRepo;
    private final ProjectRepository projectRepo;
    private final TaskRepository taskRepo;
    private final TaskService taskService;
    private final AzureDevOpsClient azure;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    // ── đọc cấu hình ────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public SystemConfigDto get() {
        SystemConfig cfg = configRepo.findTopByOrderByConfigIdAsc().orElse(null);
        return toDto(cfg);
    }

    // ── lưu cấu hình ────────────────────────────────────────────────────

    @Transactional
    public SystemConfigDto save(SaveSystemConfigRequest req) {
        SystemConfig cfg = configRepo.findTopByOrderByConfigIdAsc()
                .orElseGet(() -> SystemConfig.builder().build());

        cfg.setOrganization(req.getOrganization().trim());
        // PAT trống = giữ nguyên token cũ (cho phép đổi org không cần nhập lại)
        if (req.getPat() != null && !req.getPat().isBlank()) {
            cfg.setPatToken(req.getPat().trim());
        }
        if (req.getApiVersion() != null && !req.getApiVersion().isBlank()) {
            cfg.setApiVersion(req.getApiVersion().trim());
        }
        if (req.getSyncIntervalMinutes() != null) {
            cfg.setSyncIntervalMinutes(req.getSyncIntervalMinutes());
        }
        cfg.setUpdatedBy(currentUser.getAccount().getUsername());
        cfg.setUpdatedAt(OffsetDateTime.now());
        cfg = configRepo.save(cfg);

        // Audit KHÔNG ghi PAT — chỉ ghi org/apiVersion
        audit.log(currentUser.getAccount(), "SystemConfig", cfg.getConfigId(), "UPDATE",
                null, "{\"organization\":\"" + cfg.getOrganization()
                        + "\",\"patChanged\":" + (req.getPat() != null && !req.getPat().isBlank()) + "}");
        return toDto(cfg);
    }

    // ── test connection ─────────────────────────────────────────────────

    public Map<String, Object> testConnection(TestConnectionRequest req) {
        int count = azure.testConnection(
                req != null ? req.getOrganization() : null,
                req != null ? req.getPat() : null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        out.put("projectCount", count);
        out.put("message", "Kết nối Azure DevOps thành công — thấy " + count + " project.");
        return out;
    }

    // ── manual sync (FDS: Manual Sync button) ───────────────────────────

    /**
     * Kéo work item cho MỌI project đã liên kết azureDevopsProjectId.
     * Lỗi từng project không chặn project khác; kết quả tổng hợp ghi vào
     * sync status (SUCCESS / PARTIAL / FAILED) hiển thị trên SCR-53.
     */
    @Transactional
    public SystemConfigDto manualSync() {
        List<Project> linked = projectRepo.findByDeletedFalseOrderByCreatedAtDesc().stream()
                .filter(p -> p.getAzureDevopsProjectId() != null && !p.getAzureDevopsProjectId().isBlank())
                .collect(Collectors.toList());

        int ok = 0, failed = 0, items = 0;
        StringBuilder errors = new StringBuilder();
        for (Project p : linked) {
            try {
                Object imported = taskService.importForProject(p);
                if (imported instanceof Collection) {
                    items += ((Collection<?>) imported).size();
                } else if (imported instanceof Object[]) {
                    items += ((Object[]) imported).length;
                }
                ok++;
            } catch (Exception e) {
                failed++;
                if (errors.length() < 700) {
                    errors.append('[').append(p.getProjectName()).append("] ")
                          .append(e.getMessage()).append("; ");
                }
            }
        }

        SystemConfig cfg = configRepo.findTopByOrderByConfigIdAsc()
                .orElseGet(() -> SystemConfig.builder().build());
        cfg.setLastSyncAt(OffsetDateTime.now());
        String status = failed == 0 ? "SUCCESS" : (ok > 0 ? "PARTIAL" : "FAILED");
        if (linked.isEmpty()) status = "SUCCESS";
        cfg.setLastSyncStatus(status);
        String msg = "Đồng bộ " + ok + "/" + linked.size() + " project, " + items + " work item.";
        if (failed > 0) msg += " Lỗi: " + errors;
        cfg.setLastSyncMessage(msg.length() > 990 ? msg.substring(0, 990) : msg);
        cfg.setUpdatedAt(OffsetDateTime.now());
        configRepo.save(cfg);

        // Sync errors → System Log (SCR-46) theo FDS
        if (failed > 0) {
            audit.log(currentUser.getAccount(), "SystemConfig",
                    cfg.getConfigId(), "SYNC_ERROR", null,
                    "{\"failedProjects\":" + failed + "}");
        }
        return toDto(cfg);
    }

    // ── synced data table ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> syncedItems() {
        return taskRepo.findByAzureWorkItemIdNotNullAndDeletedFalseOrderByUpdatedAtDesc().stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("taskId", t.getTaskId());
                    m.put("title", t.getTitle());
                    m.put("projectName", t.getProject() != null ? t.getProject().getProjectName() : null);
                    m.put("azureWorkItemId", t.getAzureWorkItemId());
                    m.put("azureSyncStatus", t.getAzureSyncStatus());
                    m.put("status", t.getStatus());
                    m.put("updatedAt", t.getUpdatedAt() != null ? t.getUpdatedAt() : t.getCreatedAt());
                    return m;
                })
                .collect(Collectors.toList());
    }

    // ── project mapping list (read-only reference, FDS) ─────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> projectMappings() {
        return projectRepo.findByDeletedFalseOrderByCreatedAtDesc().stream()
                .map(p -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("projectId", p.getProjectId());
                    m.put("projectName", p.getProjectName());
                    m.put("azureDevopsProjectId", p.getAzureDevopsProjectId());
                    m.put("ownerPmName", p.getOwnerPm() != null ? p.getOwnerPm().getFullName() : null);
                    return m;
                })
                .collect(Collectors.toList());
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private SystemConfigDto toDto(SystemConfig cfg) {
        return SystemConfigDto.builder()
                .organization(cfg != null ? cfg.getOrganization() : null)
                .patMasked(cfg != null ? mask(cfg.getPatToken()) : null)
                .patSet(cfg != null && cfg.getPatToken() != null && !cfg.getPatToken().isBlank())
                .apiVersion(cfg != null ? cfg.getApiVersion() : null)
                .syncIntervalMinutes(cfg != null ? cfg.getSyncIntervalMinutes() : null)
                .configured(azure.isConfigured())
                .configSource(azure.configSource())
                .lastSyncAt(cfg != null ? cfg.getLastSyncAt() : null)
                .lastSyncStatus(cfg != null ? cfg.getLastSyncStatus() : null)
                .lastSyncMessage(cfg != null ? cfg.getLastSyncMessage() : null)
                .updatedBy(cfg != null ? cfg.getUpdatedBy() : null)
                .updatedAt(cfg != null ? cfg.getUpdatedAt() : null)
                .build();
    }

    /** "abcd1234efgh" -> "••••••••efgh" — không bao giờ trả plaintext PAT. */
    private String mask(String pat) {
        if (pat == null || pat.isBlank()) return null;
        String tail = pat.length() > 4 ? pat.substring(pat.length() - 4) : "";
        return "••••••••" + tail;
    }
}
