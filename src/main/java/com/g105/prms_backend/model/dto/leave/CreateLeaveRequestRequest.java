package com.g105.prms_backend.model.dto.leave;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-09 request fields: leave type, start date, end date, reason (SCR-03 modal).
 *
 * <p>DTO đầu vào cho bước STAFF tạo đơn nghỉ phép.
 *
 * <p>Ai gửi: STAFF (chỉ vai trò STAFF được tạo đơn cho chính mình — người gửi
 * được suy ra từ JWT chứ không truyền trong body, nên không có field staffId).
 * Ai nhận: backend, qua endpoint {@code POST /api/leave-requests}.
 *
 * <p>Bước trong luồng: bước đầu tiên. Đơn tạo xong luôn ở trạng thái PENDING;
 * khi còn PENDING nhân viên tự huỷ được, sau đó cấp duyệt mới ra quyết định.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateLeaveRequestRequest {

    /** Loại nghỉ phép (nghỉ năm, nghỉ ốm...); không bắt buộc nên có thể để trống. */
    private String type;

    /**
     * Ngày bắt đầu nghỉ. Bắt buộc vì đây là mốc để service kiểm tra hai quy tắc
     * nghiệp vụ: không được đăng ký nghỉ lùi về quá khứ và không được trùng
     * khoảng thời gian với đơn PENDING/ACCEPTED khác của chính nhân viên.
     */
    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    private LocalDate startDate;

    /** Ngày kết thúc nghỉ; service yêu cầu phải bằng hoặc sau {@code startDate}. */
    @NotNull(message = "Ngày kết thúc là bắt buộc")
    private LocalDate endDate;

    /**
     * Lý do xin nghỉ, bắt buộc để cấp duyệt có căn cứ quyết định.
     * Giới hạn 255 ký tự cho khớp độ dài cột tương ứng trong DB.
     */
    @NotBlank(message = "Lý do là bắt buộc")
    @Size(max = 255, message = "Lý do tối đa 255 ký tự")
    private String reason;
}