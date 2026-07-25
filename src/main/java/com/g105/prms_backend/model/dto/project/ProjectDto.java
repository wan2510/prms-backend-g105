package com.g105.prms_backend.model.dto.project;

import java.time.OffsetDateTime;
import java.time.LocalDate;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProjectDto {
    private Long projectId;
    private String projectName;
    /** ACTIVE | COMPLETED | CANCELLED. */
    private String status;
    private String azureDevopsProjectId;
    private Integer ownerPmId;
    private String ownerPmName;
    private LocalDate startDate;
    private LocalDate endDate;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    /** Ghi chú kết quả đồng bộ Azure khi tạo dự án (null = không có vấn đề). */
    private String azureSyncNote;
}
