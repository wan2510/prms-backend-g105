package com.g105.prms_backend.model.dto.leave;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-08 request fields: decision APPROVE | REJECT. SCR-08: rejection requires a
 * reason (validated in service because it is conditional on the decision).
 *
 * <p>DTO đầu vào cho bước cấp duyệt ra quyết định trên một đơn nghỉ phép đang
 * PENDING, qua endpoint {@code PATCH /api/leave-requests/{id}/decision}.
 *
 * <p>Ai gửi: TEAM_LEAD quản lý nhân viên đứng đơn — endpoint được bảo vệ bằng
 * {@code @PreAuthorize("hasRole('TEAM_LEAD')")} và service còn kiểm tra lần hai
 * rằng người gọi đúng là TL của team nhân viên đó ({@code requireLeadsTeamOf}).
 * RESOURCE_MANAGER KHÔNG ra quyết định trên đơn: RM chỉ xem toàn trung tâm và có
 * thể mở lại đơn đã quyết định để yêu cầu xem xét lại. Ai nhận: backend; chỉ đơn
 * còn PENDING mới nhận quyết định, đơn đã quyết định rồi sẽ bị từ chối với lỗi
 * xung đột trạng thái.
 *
 * <p>Lưu ý ánh xạ trạng thái: giá trị {@code APPROVE} ở đây KHÔNG được lưu
 * nguyên vào DB — khi duyệt, trạng thái ghi xuống DB là {@code 'ACCEPTED'}
 * (không phải {@code 'APPROVED'}); khi từ chối thì lưu {@code 'REJECTED'}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveDecisionRequest {

    /**
     * Quyết định của người duyệt, chỉ chấp nhận đúng hai giá trị
     * {@code APPROVE} hoặc {@code REJECT}; ràng buộc bằng regex ngay ở tầng DTO
     * để chặn giá trị lạ trước khi service đụng tới dữ liệu.
     */
    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "APPROVE|REJECT", message = "Quyết định phải là APPROVE hoặc REJECT")
    private String decision;

    /**
     * Lý do quyết định. Không bắt buộc ở tầng DTO vì tính bắt buộc phụ thuộc vào
     * {@code decision}: service bắt buộc phải có lý do khi REJECT (để nhân viên
     * biết vì sao bị từ chối), còn khi APPROVE thì được phép bỏ trống.
     */
    @Size(max = 300, message = "Lý do tối đa 300 ký tự")
    private String reason;
}
