package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * FT-57 / UC-40 — on-demand HR report: staffing changes (new hires,
 * resignations), recruitment status and training/evaluation activity for a
 * chosen period. Computed live by the backend (single source of truth).
 *
 * <p>Backend gửi cho HR sau khi HR chọn khoảng thời gian và bấm xem báo cáo; cũng
 * chính là dữ liệu dùng để xuất file Excel ở bước sau, nên số liệu trên màn hình
 * và trong file luôn khớp nhau.</p>
 *
 * <p>Endpoint: GET /api/hr/reports?from=&to= (và GET /api/hr/reports/export cho
 * bản Excel) — chỉ HR. Service từ chối nếu thiếu mốc thời gian hoặc to sớm hơn from.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrStaffingReportDto {

    private LocalDate fromDate;
    private LocalDate toDate;

    /** Số nhân viên có ngày bắt đầu làm việc (activeFrom) nằm trong khoảng đã chọn. */
    private long newHiresCount;
    /** Số nhân viên có ngày kết thúc làm việc (activeTo) nằm trong khoảng đã chọn. */
    private long resignationsCount;

    /**
     * Hiring requests created in the period, grouped by status.
     * Khoá đã viết hoa; yêu cầu không có trạng thái được gom vào "UNKNOWN".
     */
    private Map<String, Long> recruitmentByStatus;

    /**
     * Training/evaluation summary line (completed skill evaluations in period).
     * Câu tóm tắt dựng sẵn ở Backend: số lượt đánh giá kỹ năng đã thực hiện và số
     * hồ sơ được HR cập nhật kỹ năng trong kỳ, để FE và file Excel dùng chung.
     */
    private String trainingNote;

    private List<StaffChange> newHires;
    private List<StaffChange> resignations;

    /** Một dòng biến động nhân sự trong kỳ (vào mới hoặc nghỉ việc). */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffChange {
        private Integer staffId;
        private String fullName;
        private String team;
        /** activeFrom for new hires, activeTo for resignations (ISO date). */
        private LocalDate date;
    }
}
