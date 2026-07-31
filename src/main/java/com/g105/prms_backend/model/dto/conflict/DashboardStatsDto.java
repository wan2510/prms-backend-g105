package com.g105.prms_backend.model.dto.conflict;

import lombok.Builder;
import lombok.Data;

/**
 * RM Dashboard — thẻ số liệu tổng quan.
 * GIAI ĐOẠN 4: bổ sung 3 trường số liệu thật (pendingRequestsCount,
 * activeAllocationPlansCount, hiringWaitingCount) mà FE ResourceManagerDashboard
 * đang chờ; trước đây 3 thẻ này để mặc định 0 vì Backend chưa trả về.
 *
 * <p>Backend gửi cho RESOURCE_MANAGER khi RM mở trang chủ (bước đầu tiên trước
 * khi đi vào xử lý xung đột / duyệt yêu cầu nguồn lực).
 * Endpoint: GET /api/conflicts/dashboard/stats — chỉ RESOURCE_MANAGER.</p>
 */
@Data
@Builder
public class DashboardStatsDto {
    // Service duyệt toàn bộ nhân sự, cộng % phân bổ của từng người rồi xếp vào
    // 3 nhóm: 0% (rảnh) / 1–100% (đang có việc) / >100% (quá tải, nguồn sinh conflict case).
    private long availableCount;
    private long allocatedCount;
    private long overCount;
    /** Số báo cáo đã gửi (status SENT) đang chờ RM xem — đồng bộ với danh sách pending-reports. */
    private long pendingReportsCount;
    /** Hiệu suất trung bình toàn công ty = tổng % phân bổ / tổng số nhân sự, chặn trần ở 100. */
    private double totalUtilization;

    // ── Bổ sung Giai đoạn 4 ──
    private long pendingRequestsCount;        // Resource request (hiring_request) đang PENDING
    private long activeAllocationPlansCount;  // Assignment đang hiệu lực (Active/Confirmed)
    private long hiringWaitingCount;          // Hiring request chờ HR xử lý (APPROVED/INPROGRESS)
}
