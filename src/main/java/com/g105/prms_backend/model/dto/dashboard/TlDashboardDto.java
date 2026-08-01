package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-23 — Team Lead dashboard (số liệu tính live từ dữ liệu thật).
 *
 * <p>Backend gửi cho TEAM_LEAD đang đăng nhập; số liệu lọc theo team mà TL phụ
 * trách, tính trực tiếp từ StaffMember/SkillUpdateRequest/EvaluationSchedule/
 * ConflictCase/AllocationRequest.</p>
 *
 * <p>Bước trong luồng: màn hình đầu tiên sau khi TL đăng nhập, dẫn sang hai việc
 * chính của TL — chọn ứng viên cho yêu cầu nguồn lực và xử lý lịch đánh giá kỹ năng.</p>
 *
 * <p>Endpoint: GET /api/tl/dashboard — chỉ TEAM_LEAD.</p>
 */
@Data
@Builder
public class TlDashboardDto {
    private long teamMemberCount;        // Thành viên thuộc team TL phụ trách
    private long openSkillRequestCount;  // Skill request đang mở của team (PENDING/SCHEDULED/REVIEWED)
    private long teamConflictCount;      // Conflict chưa CLOSED của thành viên team
    private long pendingEvaluationCount; // Lịch đánh giá kỹ năng đang chờ Staff phản hồi (PENDING)
    // Lưu ý: đếm mọi yêu cầu còn SUBMITTED trong hệ thống (chưa lọc theo team),
    // dùng như badge "cần xử lý" nhắc TL vào chọn ứng viên cho PM duyệt tiếp.
    private long pendingAllocationRequestCount; // Yêu cầu nguồn lực đang chờ TL chọn nhân sự (SUBMITTED)
}
