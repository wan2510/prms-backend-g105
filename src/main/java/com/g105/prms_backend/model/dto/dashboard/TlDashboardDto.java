package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/** SCR-23 — Team Lead dashboard (số liệu tính live từ dữ liệu thật). */
@Data
@Builder
public class TlDashboardDto {
    private long teamMemberCount;        // Thành viên thuộc team TL phụ trách
    private long openSkillRequestCount;  // Skill request đang mở của team (PENDING/SCHEDULED/REVIEWED)
    private long teamConflictCount;      // Conflict chưa CLOSED của thành viên team
    private long pendingEvaluationCount; // Lịch đánh giá kỹ năng đang chờ Staff phản hồi (PENDING)
    private long pendingAllocationRequestCount; // Yêu cầu nguồn lực đang chờ TL chọn nhân sự (SUBMITTED)
}
