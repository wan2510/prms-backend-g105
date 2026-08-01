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

    private String requestedByName;
    private Integer requestedStaffId;
    private String requestedStaffName;

    /** TL phụ trách yêu cầu (PM chỉ định lúc tạo, hoặc TL đã xử lý). */
    private Integer assignedTlStaffId;
    private String reviewedByTlName;

    /** Id kèm theo tên: PM cần id để đổ ngược vào form Sửa yêu cầu. */
    private Integer jobPositionId;
    private String jobPositionName;
    private Integer jobLevelId;
    private String jobLevelName;
    private List<Integer> requiredSkillIds;
    private List<String> requiredSkillNames;
    private Integer quantity;
    private BigDecimal effortPercent;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private String requestNote;
    private String reviewNote;
    private Long conflictId;
    private OffsetDateTime createdAt;
}
