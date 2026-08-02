package com.g105.prms_backend.model.dto.timesheet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body do người duyệt gửi để chốt một bản ghi chấm công:
 * {@code PATCH /api/timesheets/{id}/decision}.
 *
 * <p>Ai gửi: TEAM_LEAD (duyệt cho nhân sự trong team mình) hoặc
 * PROJECT_MANAGER (duyệt cho dự án mình sở hữu) — controller suy ra phạm vi từ
 * role và service kiểm tra lại quyền trên đúng bản ghi.</p>
 *
 * <p>Vị trí trong luồng: bước cuối, chỉ áp dụng cho bản ghi còn SUBMITTED. Đã
 * duyệt hoặc đã từ chối thì không xử lý lại được (trả 409) và nhân viên cũng
 * không xóa được nữa.</p>
 */
@Data
public class TimesheetDecisionRequest {

    /**
     * Là hành động chứ không phải trạng thái: APPROVE quy đổi thành status
     * APPROVED (đồng thời xóa lý do từ chối cũ), REJECT thành REJECTED. Giá trị
     * khác trả 400. So sánh không phân biệt hoa thường và bỏ khoảng trắng thừa.
     *
     * APPROVE | REJECT. */
    @NotBlank(message = "decision là bắt buộc (APPROVE/REJECT)")
    private String decision;

    /**
     * Bắt buộc khi REJECT (bỏ trống thì trả 400) vì nhân viên cần biết vì sao
     * giờ công bị bác để khai lại cho đúng. Không thể đánh @NotBlank vì khi
     * duyệt thì field này để trống mới là hợp lệ.
     */
    @Size(max = 500)
    private String rejectReason;
}
