package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-23 — Project Manager dashboard (số liệu tính live từ dữ liệu thật).
 *
 * <p>Backend gửi cho PROJECT_MANAGER đang đăng nhập; mọi con số đều lọc theo các
 * dự án mà chính PM đó sở hữu, tính trực tiếp từ Project/Assignment/ConflictCase/
 * AllocationRequest chứ không lấy từ bảng thống kê hay cache.</p>
 *
 * <p>Bước trong luồng: màn hình đầu tiên sau khi PM đăng nhập; pendingApprovalCount
 * đóng vai trò badge "cần xử lý" dẫn PM sang bước duyệt ứng viên do TL chọn.</p>
 *
 * <p>Endpoint: GET /api/pm/dashboard — chỉ PROJECT_MANAGER.</p>
 */
@Data
@Builder
public class PmDashboardDto {
    private long managedProjectsCount;   // Dự án PM sở hữu (project.ownerPm = current)
    private long teamMemberCount;        // Số nhân sự khác nhau đang tham gia các dự án của PM
    private long activeAssignmentCount;  // Phân công đang hiệu lực trong các dự án của PM
    private long openConflictCount;      // Conflict chưa CLOSED liên quan dự án của PM
    private long pendingApprovalCount;   // Yêu cầu nguồn lực TL đã gửi ứng viên, chờ PM duyệt (REVIEWED)
}
