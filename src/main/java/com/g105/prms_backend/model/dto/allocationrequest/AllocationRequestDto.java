package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/** DTO hiển thị yêu cầu nguồn lực (SCR-47/48). */
@Data
@Builder
public class AllocationRequestDto {
    private Long id;
    private Long projectId;
    private String projectName;

    /** Timeline dự án — để TL/PM đối chiếu khoảng thời gian yêu cầu có lệch không. */
    private LocalDate projectStartDate;
    private LocalDate projectEndDate;

    private Long taskId;
    private String taskTitle;

    /** Timeline task (nếu yêu cầu gắn với 1 task cụ thể). */
    private LocalDate taskStartDate;
    private LocalDate taskDueDate;

    /** Cột mốc / phạm vi mà yêu cầu phục vụ (id để đổ ngược vào form Sửa). */
    private Long milestoneId;
    private String milestoneName;
    private Long scopeId;
    private String scopeName;

    private String requestedByName;
    private Integer requestedStaffId;
    private String requestedStaffName;

    /** TL được hệ thống ĐỊNH TUYẾN theo Vị trí (hoặc TL đã xử lý yêu cầu). */
    private String reviewedByTlName;

    /** Id kèm theo tên: PM cần id để đổ ngược vào form Sửa yêu cầu. */
    private Integer jobPositionId;
    private String jobPositionName;
    private Integer jobLevelId;
    private String jobLevelName;
    private List<Integer> requiredSkillIds;
    private List<String> requiredSkillNames;
    private Integer quantity;
    /**
     * Phần công suất giữ chỗ cho một người, đơn vị phần trăm mỗi ngày công.
     * Là giá trị hệ thống TỰ SINH từ {@link #plannedHours} — không nhận từ form.
     */
    private BigDecimal effortPercent;
    /**
     * Số giờ kế hoạch tương ứng với {@link #effortPercent}, suy ngược ra từ phần
     * trăm và khoảng ngày. Cột giờ không tồn tại trong schema (chỉ lưu phần trăm),
     * nên giá trị này được tính lại mỗi lần trả về để màn hình sửa điền đúng ô số
     * giờ mà người dùng đã nhập lúc tạo.
     */
    private BigDecimal plannedHours;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private String requestNote;
    private String reviewNote;
    private Long conflictId;
    /** Khoá gom nhóm các yêu cầu con của cùng một lần PM tạo (xem entity). */
    private Long groupId;
    /** Số thứ tự vị trí trong nhóm. */
    private Integer positionNo;
    private OffsetDateTime createdAt;
}
