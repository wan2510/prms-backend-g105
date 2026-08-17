package com.g105.prms_backend.model.dto.planning;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-29 / UC-21 — ProjectMilestone row.
 *
 * <p>DTO đầu ra mô tả một cột mốc trong kế hoạch dự án. Backend gửi cho client
 * ở bước xem danh sách planning ({@code GET /api/pm/planning/milestones}) — PM
 * xem dự án mình sở hữu, DIRECTOR xem read-only mọi dự án — và trả về sau khi
 * tạo/cập nhật cột mốc ({@code POST}, {@code PUT /api/pm/planning/milestones}).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneDto {
    private Long milestoneId;
    private Long projectId;
    private String projectName;
    private String name;
    private LocalDate startDate;
    private LocalDate endDate;
    private String description;
    /**
     * Tiến độ cột mốc, nhận đúng một trong các giá trị mà service chấp nhận:
     * PENDING | IN_PROGRESS | COMPLETED | DELAYED | CANCELLED. Cột mốc mới tạo
     * luôn ở PENDING. CANCELLED được dùng thay cho việc xoá cột mốc, vì hệ thống
     * cố ý không có endpoint xoá — lịch sử kế hoạch phải giữ lại để đối chiếu.
     */
    private String status;
    private OffsetDateTime createdAt;
}
