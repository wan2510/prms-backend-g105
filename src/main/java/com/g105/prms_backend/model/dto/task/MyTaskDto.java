package com.g105.prms_backend.model.dto.task;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * Task hiển thị trên màn Timesheet (workflow xác nhận hoàn thành).
 * Dùng chung cho Staff ("Timesheet của tôi") và PM ("Duyệt task nộp về").
 */
@Data
@Builder
public class MyTaskDto {
    private Long taskId;
    private String title;
    private String description;
    private String status;
    private Long projectId;
    private String projectName;
    private Long milestoneId;
    private String milestoneName;
    private LocalDate startDate;
    private LocalDate dueDate;
    private String priority;
    private Integer assignedStaffId;
    private String assignedStaffName;
    /** Lý do PM từ chối (khi status = REQUESTING) — hiển thị lại cho Staff. */
    private String reviewNote;
    private OffsetDateTime createdAt;
}
