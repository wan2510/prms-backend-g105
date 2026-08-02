package com.g105.prms_backend.model.dto.planning;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-29 / UC-22 — cập nhật scope item.
 *
 * <p>DTO đầu vào cho bước PM sửa một mục phạm vi công việc đã khai, qua endpoint
 * {@code PUT /api/pm/planning/scope-items/{id}}. Chỉ PM sở hữu dự án chứa mục
 * đó gọi được.
 *
 * <p>Không có {@code projectId}: mục scope luôn thuộc về dự án ban đầu, không
 * được chuyển sang dự án khác.
 */
@Data
public class UpdateScopeItemRequest {

    /** Nội dung hạng mục sau khi sửa; vẫn bắt buộc để không tồn tại mục rỗng. */
    @NotBlank(message = "Mô tả scope là bắt buộc")
    @Size(max = 500)
    private String description;

    /**
     * BR-01: bắt buộc chọn In-Scope (true) hay Out-of-Scope (false).
     *
     * <p>Đây là thao tác chuyển một hạng mục vào/ra khỏi phạm vi cam kết, nên
     * client phải gửi giá trị tường minh; để null sẽ bị chặn ngay ở tầng DTO
     * thay vì âm thầm bị hiểu thành Out-of-Scope.
     */
    @NotNull(message = "Phải chọn In-Scope hoặc Out-of-Scope")
    private Boolean inScope;

    @Size(max = 500)
    private String notes;
}
