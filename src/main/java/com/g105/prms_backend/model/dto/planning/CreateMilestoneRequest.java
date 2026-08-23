package com.g105.prms_backend.model.dto.planning;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-29 / UC-21 — tạo milestone.
 *
 * <p>DTO đầu vào cho bước PM thêm một cột mốc vào kế hoạch dự án, qua endpoint
 * {@code POST /api/pm/planning/milestones}.
 *
 * <p>Ai gửi: PROJECT_MANAGER và phải là PM sở hữu chính dự án đó — endpoint chỉ
 * cho vai trò PROJECT_MANAGER, còn service kiểm tra thêm quyền sở hữu dự án.
 * DIRECTOR chỉ được xem planning (read-only) nên không dùng DTO này.
 *
 * <p>ProjectMilestone mới luôn được service khởi tạo ở trạng thái PENDING; DTO này
 * không cho client tự chọn trạng thái ban đầu.
 */
@Data
public class CreateMilestoneRequest {

    /**
     * Dự án chứa cột mốc. Bắt buộc vì đây là căn cứ để service xác định người
     * gọi có đúng là PM sở hữu dự án hay không, và để đối chiếu khoảng thời gian
     * của milestone với lịch dự án.
     */
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotBlank(message = "Tên milestone là bắt buộc")
    @Size(max = 150)
    private String name;

    /**
     * Ngày bắt đầu cột mốc. Bắt buộc vì service áp quy tắc: milestone phải nằm
     * trọn trong lịch dự án, không được bắt đầu trước ngày khởi động dự án.
     */
    @NotNull(message = "Start date là bắt buộc")
    private LocalDate startDate;

    /**
     * Ngày kết thúc cột mốc, phải bằng hoặc sau {@code startDate} và không được
     * vượt quá ngày kết thúc của dự án.
     */
    @NotNull(message = "End date là bắt buộc")
    private LocalDate endDate;

    @Size(max = 500)
    private String description;
}
