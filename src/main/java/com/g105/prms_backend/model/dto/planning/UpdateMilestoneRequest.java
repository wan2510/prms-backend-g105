package com.g105.prms_backend.model.dto.planning;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-29 / UC-21 — cập nhật milestone (BR-02: đặt status=CANCELLED thay cho xoá).
 *
 * <p>DTO đầu vào cho bước PM chỉnh sửa một cột mốc đã có, qua endpoint
 * {@code PUT /api/pm/planning/milestones/{id}}. Chỉ PM sở hữu dự án chứa cột
 * mốc mới gọi được; DIRECTOR chỉ có quyền xem.
 *
 * <p>Không có {@code projectId} vì cột mốc không được chuyển sang dự án khác —
 * dự án được suy ra từ chính cột mốc đang sửa (định danh nằm trên đường dẫn).
 */
@Data
public class UpdateMilestoneRequest {

    @NotBlank(message = "Tên milestone là bắt buộc")
    @Size(max = 150)
    private String name;

    /**
     * Ngày bắt đầu sau khi sửa; bắt buộc vì mỗi lần cập nhật service đều kiểm
     * tra lại khoảng thời gian có còn nằm trong lịch dự án hay không.
     */
    @NotNull(message = "Start date là bắt buộc")
    private LocalDate startDate;

    /** Ngày kết thúc sau khi sửa, phải bằng hoặc sau {@code startDate}. */
    @NotNull(message = "End date là bắt buộc")
    private LocalDate endDate;

    @Size(max = 500)
    private String description;

    /**
     * Trạng thái mới: PENDING | IN_PROGRESS | COMPLETED | DELAYED | CANCELLED
     * (service chuẩn hoá về chữ hoa và từ chối giá trị ngoài danh sách này).
     * Bỏ trống thì giữ nguyên trạng thái cũ. Đây cũng là đường duy nhất để "xoá"
     * một cột mốc: đặt CANCELLED, vì hệ thống không có endpoint xoá milestone.
     */
    private String status;
}
