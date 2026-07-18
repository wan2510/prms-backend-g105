package com.g105.prms_backend.model.dto.conflict;

import lombok.Builder;
import lombok.Data;

/**
 * RM Dashboard — thẻ số liệu tổng quan.
 * GIAI ĐOẠN 4: bổ sung 3 trường số liệu thật (pendingRequestsCount,
 * activeAllocationPlansCount, hiringWaitingCount) mà FE ResourceManagerDashboard
 * đang chờ; trước đây 3 thẻ này để mặc định 0 vì Backend chưa trả về.
 */
@Data
@Builder
public class DashboardStatsDto {
    private long availableCount;
    private long allocatedCount;
    private long overCount;
    private long pendingReportsCount;
    private double totalUtilization;

    // ── Bổ sung Giai đoạn 4 ──
    private long pendingRequestsCount;        // Resource request (hiring_request) đang PENDING
    private long activeAllocationPlansCount;  // Assignment đang hiệu lực (Active/Confirmed)
    private long hiringWaitingCount;          // Hiring request chờ HR xử lý (APPROVED/INPROGRESS)
}
