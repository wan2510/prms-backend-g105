package com.g105.prms_backend.model.dto.planning;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-29 / UC-22 — tạo scope item.
 *
 * <p>DTO đầu vào cho bước PM khai báo một mục phạm vi công việc (ProjectScope)
 * của dự án, qua endpoint {@code POST /api/pm/planning/scope-items}.
 *
 * <p>Ai gửi: PROJECT_MANAGER sở hữu dự án (endpoint chặn theo vai trò, service
 * kiểm tra tiếp quyền sở hữu). DIRECTOR chỉ xem được danh sách scope.
 */
@Data
public class CreateScopeItemRequest {

    /** Dự án chứa scope item; bắt buộc để service xác thực quyền sở hữu dự án. */
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /**
     * Nội dung hạng mục phạm vi. Bắt buộc vì đây chính là điều khoản dùng để
     * đối chiếu khi tranh luận việc gì thuộc/không thuộc dự án.
     */
    @NotBlank(message = "Mô tả scope là bắt buộc")
    @Size(max = 500)
    private String description;

    /**
     * BR-01: bắt buộc chọn In-Scope (true) hay Out-of-Scope (false).
     *
     * <p>Kiểu {@code Boolean} (không phải {@code boolean}) để phân biệt "client
     * quên chọn" (null, bị chặn bởi ràng buộc bắt buộc) với "chọn Out-of-Scope"
     * (false) — nếu dùng kiểu nguyên thuỷ thì hai trường hợp này lẫn vào nhau và
     * mục quên khai sẽ âm thầm bị hiểu là nằm ngoài phạm vi.
     */
    @NotNull(message = "Phải chọn In-Scope hoặc Out-of-Scope")
    private Boolean inScope;

    /** Ghi chú thêm cho hạng mục (điều kiện, giới hạn); không bắt buộc. */
    @Size(max = 500)
    private String notes;
}
