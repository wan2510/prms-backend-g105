package com.g105.prms_backend.model.dto.dashboard;

import java.util.List;

import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;

import lombok.Builder;
import lombok.Data;

/**
 * BF-09 — số liệu tổng hợp cho Director Dashboard (SCR-23).
 *
 * <p>Backend gửi cho DIRECTOR khi giám đốc mở trang chủ; gộp 1 lần gọi thay vì để
 * FE ghép nhiều API. Đây là bước "nhìn toàn cảnh" trước khi Director đi vào hai
 * việc cần quyết định: duyệt escalation và duyệt ngân sách tuyển dụng.</p>
 *
 * <p>Endpoint: GET /api/director/dashboard — chỉ DIRECTOR.</p>
 */
@Data
@Builder
public class DirectorDashboardDto {
    /** Tổng số dự án trong hệ thống. */
    private long projectsCount;
    /** Tổng số nhân sự đang hoạt động (kèm thông tin team). */
    private long resourcesCount;
    /**
     * Tỷ lệ nhân sự đã có việc, làm tròn: số người có tổng % phân bổ > 0 chia cho
     * tổng nhân sự đang hoạt động. Lưu ý đây là tỷ lệ "được sử dụng", không phải
     * trung bình mức tải của từng người.
     */
    private int avgUtilization;
    /** Số escalation case còn ở trạng thái PENDING — chính là việc đang chờ Director quyết định. */
    private long escalationsCount;
    /** 5 báo cáo mới nhất, cắt từ danh sách báo cáo toàn công ty. */
    private List<ReportDto> recentReports;
    /** Yêu cầu tuyển dụng đang PENDING, tức đang chờ Director duyệt ngân sách. */
    private List<HiringRequestDto> pendingHiringRequests;
}
