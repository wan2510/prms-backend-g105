package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/** SCR-23 — Staff dashboard (số liệu tính live từ dữ liệu thật). */
@Data
@Builder
public class StaffDashboardDto {
    private long activeProjectCount;      // Số dự án đang tham gia (assignment đang hiệu lực)
    private int totalAllocationPercent;   // Tổng % phân bổ hiện tại
    private long upcomingAssignmentCount; // Phân công sắp bắt đầu (startDate > hôm nay)
    private long openSkillRequestCount;   // Skill request của bản thân đang mở
}
