package com.g105.prms_backend.model.dto.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * DTO chỉ đọc mô tả một bản ghi chấm công, dùng chung cho cả người khai và
 * người duyệt.
 *
 * <p>Ai nhận và ở bước nào: STAFF xem giờ công của chính mình
 * ({@code GET /api/timesheets/mine}, lọc tùy chọn theo trạng thái) và nhận lại
 * DTO này ngay sau khi tạo; TEAM_LEAD/PROJECT_MANAGER xem hàng chờ duyệt
 * ({@code GET /api/timesheets/review}) và nhận lại sau khi quyết định.</p>
 */
@Data
@Builder
public class TimesheetDto {
    private Long timesheetId;
    private Integer staffId;
    private String staffName;
    private Long projectId;
    private String projectName;
    private LocalDate workDate;
    /** Số giờ đã khai cho ngày và dự án này. */
    private BigDecimal loggedHours;
    /** Mô tả công việc do nhân viên khai kèm. */
    private String note;
    /**
     * Vòng đời bản ghi: SUBMITTED khi vừa khai (còn sửa/xóa được) -> APPROVED
     * hoặc REJECTED sau khi TL/PM quyết định. Đã rời khỏi SUBMITTED thì bản ghi
     * bị khóa: không xóa và không quyết định lại được.
     *
     * SUBMITTED | APPROVED | REJECTED. */
    private String status;
    /** Chỉ có giá trị khi bị từ chối; được xóa trắng nếu bản ghi sau đó được duyệt. */
    private String rejectReason;
    /** Tên TL/PM đã xử lý; null khi bản ghi còn chờ duyệt. */
    private String reviewedByName;
    /** Mốc ra quyết định; null khi chưa ai duyệt. */
    private OffsetDateTime reviewedAt;
    private OffsetDateTime createdAt;
}
