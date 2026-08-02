package com.g105.prms_backend.model.dto.dashboard;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-23 — Staff dashboard (số liệu tính live từ dữ liệu thật).
 *
 * <p>Backend gửi cho STAFF đang đăng nhập; tất cả số liệu chỉ nói về chính nhân
 * viên đó (service lấy staff từ tài khoản trong SecurityContext, không nhận id từ
 * client) nên không lộ dữ liệu người khác.</p>
 *
 * <p>Bước trong luồng: màn hình đầu tiên sau khi nhân viên đăng nhập, trước khi đi
 * vào công việc được giao, timesheet hay yêu cầu cập nhật kỹ năng.</p>
 *
 * <p>Endpoint: GET /api/staff/dashboard — chỉ STAFF.</p>
 */
@Data
@Builder
public class StaffDashboardDto {
    private long activeProjectCount;      // Số dự án đang tham gia (assignment đang hiệu lực)
    // Cộng dồn allocationPercent các phân công đang hiệu lực; >100 nghĩa là đang
    // bị quá tải và nhân viên có thể tự báo cáo (raise flag) để RM xử lý.
    private int totalAllocationPercent;   // Tổng % phân bổ hiện tại
    private long upcomingAssignmentCount; // Phân công sắp bắt đầu (startDate > hôm nay)
    // "Đang mở" = trạng thái PENDING, SCHEDULED hoặc REVIEWED, tức yêu cầu vẫn còn
    // đang chạy trong luồng duyệt của HR/TL, chưa hoàn tất và chưa bị huỷ.
    private long openSkillRequestCount;   // Skill request của bản thân đang mở
}
