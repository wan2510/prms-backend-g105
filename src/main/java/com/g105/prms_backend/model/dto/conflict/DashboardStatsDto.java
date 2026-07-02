package com.g105.prms_backend.model.dto.conflict;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardStatsDto {
    private long availableCount;
    private long allocatedCount;
    private long overCount;
    private long pendingReportsCount;
    private double totalUtilization;
}