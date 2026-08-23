package com.g105.prms_backend.model.dto.hr;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-39 BR-01 — HR dashboard widgets: "staffing and skill-request summary",
 * computed live (no batch/cache).
 *
 * <p>Backend gửi cho HR khi mở trang chủ — bước nhìn tổng quan trước khi vào các
 * việc chi tiết: hồ sơ nhân viên, duyệt yêu cầu cập nhật kỹ năng, xử lý tuyển dụng.
 * Endpoint: GET /api/hr/dashboard — chỉ HR.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrDashboardDto {

    // Staffing summary
    /** Tổng hồ sơ chưa bị xoá mềm. */
    private long totalStaff;
    /** Số hồ sơ đang ở trạng thái ACTIVE — chỉ những người này mới nhận phân bổ mới. */
    private long activeStaff;
    /** Phần còn lại của tổng số (nghỉ việc, tạm ngưng...), tính bằng totalStaff - activeStaff. */
    private long inactiveStaff;
    /**
     * Đếm hồ sơ theo từng trạng thái; khoá đã được viết hoa toàn bộ để dữ liệu cũ
     * kiểu "Active" gộp chung vào "ACTIVE" thay vì tách thành hai dòng.
     */
    private Map<String, Long> staffByStatus;
    /** Hồ sơ được tạo từ ngày đầu tháng hiện tại tới nay. */
    private long newStaffThisMonth;

    // Skill-request summary
    /** Yêu cầu cập nhật kỹ năng còn đang chạy trong luồng (chưa hoàn tất, chưa huỷ). */
    private long openSkillRequests;
    /** Yêu cầu ở trạng thái PENDING — đang chờ chính HR duyệt để mở lịch đánh giá. */
    private long pendingSkillRequests;
    /** Yêu cầu đã đánh giá xong (REVIEWED) và đang chờ HR ra quyết định cuối. */
    private long reviewedAwaitingHrDecision;

    // Recruitment handover (UC-50/51: approved requests await HR action)
    // Yêu cầu tuyển dụng đã được duyệt và bàn giao sang HR để tiến hành tuyển.
    private long hiringAwaitingHrAction;

    // Leave visibility (staff currently on approved leave today)
    // Đếm theo số NGƯỜI (đã loại trùng) có đơn nghỉ đã duyệt phủ ngày hôm nay —
    // lưu ý trạng thái duyệt trong DB là ACCEPTED, không phải APPROVED.
    private long staffOnLeaveToday;
}
