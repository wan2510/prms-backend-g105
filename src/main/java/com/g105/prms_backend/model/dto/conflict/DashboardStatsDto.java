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
    private long pendingRequestsCount;        // Resource Request đang chờ Director duyệt
    private long activeAllocationPlansCount;  // Assignment đang ACTIVE
    private long hiringWaitingCount;           // Hiring Request đang chờ Director duyệt
}