package com.g105.prms_backend.model.dto.task;

import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TaskDto {
    private Long taskId;
    private Long projectId;
    private String projectName;
    private String title;
    private String description;
    private String status;
    private Integer assignedStaffId;
    private String assignedStaffName;
    private Long milestoneId;
    private String milestoneName;
    private Long scopeId;
    private String scopeDescription;
    private Long azureWorkItemId;
    private String azureSyncStatus;
    private OffsetDateTime createdAt;
}
