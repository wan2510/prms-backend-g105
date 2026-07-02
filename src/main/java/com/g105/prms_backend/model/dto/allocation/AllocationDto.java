package com.g105.prms_backend.model.dto.allocation;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationDto {
    private UUID assignmentId;
    private UUID staffId;
    private String staffName;
    private UUID projectId;
    private String projectName;
    private String role;
    private String startDate;
    private String endDate;
    private int allocationPercent;
    private String status; // "ACTIVE", "UPCOMING", "ENDED"
}