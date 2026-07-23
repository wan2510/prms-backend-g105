package com.g105.prms_backend.model.dto.admin;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-53 — trạng thái cấu hình Azure DevOps trả về FE.
 * KHÔNG BAO GIỜ chứa PAT plaintext: chỉ patMasked (••••+4 ký tự cuối).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemConfigDto {
    private String organization;
    /** null nếu chưa lưu PAT trong DB; ngược lại dạng "••••••••abcd". */
    private String patMasked;
    private boolean patSet;
    private String apiVersion;
    private Integer syncIntervalMinutes;

    /** Tổng hợp từ AzureDevOpsClient. */
    private boolean configured;
    /** DATABASE | PROPERTIES | NONE. */
    private String configSource;

    private OffsetDateTime lastSyncAt;
    /** SUCCESS | PARTIAL | FAILED. */
    private String lastSyncStatus;
    private String lastSyncMessage;
    private String updatedBy;
    private OffsetDateTime updatedAt;
}
