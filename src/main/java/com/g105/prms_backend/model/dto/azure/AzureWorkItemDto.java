package com.g105.prms_backend.model.dto.azure;

import lombok.Builder;
import lombok.Data;

/** Một Work Item (task) trên Azure DevOps. */
@Data
@Builder
public class AzureWorkItemDto {
    private Long id;
    private String title;
    private String state;
    private String workItemType;
    private String assignedTo;
}
