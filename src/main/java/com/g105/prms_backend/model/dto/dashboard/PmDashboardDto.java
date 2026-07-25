package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/** SCR-23 — Project Manager dashboard (số liệu tính live từ dữ liệu thật). */
@Data
@Builder
public class PmDashboardDto {
    private long managedProjectsCount;   // Dự án PM sở hữu (project.ownerPm = current)
    private long teamMemberCount;        // Số nhân sự khác nhau đang tham gia các dự án của PM
    private long activeAssignmentCount;  // Phân công đang hiệu lực trong các dự án của PM
    private long openConflictCount;      // Conflict chưa CLOSED liên quan dự án của PM
    private long pendingApprovalCount;   // Yêu cầu nguồn lực TL đã gửi ứng viên, chờ PM duyệt (REVIEWED)
}
