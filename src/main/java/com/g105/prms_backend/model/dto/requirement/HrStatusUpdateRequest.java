package com.g105.prms_backend.model.dto.requirement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * Body do HR gửi để chốt kết quả tuyển dụng của một yêu cầu đã được DIRECTOR duyệt.
 *
 * <p>Vị trí trong luồng: bước cuối của luồng tuyển dụng. Endpoint
 * {@code PATCH /api/hiring-requirements/{id}/hr-status}, chỉ role HR gọi được,
 * và chỉ áp dụng cho yêu cầu đang ở trạng thái APPROVED. Thực tế HR chỉ đặt
 * được FULFILLED (đã tuyển đủ); các chuyển trạng thái khác thuộc luồng riêng
 * (DIRECTOR quyết định APPROVED/REJECTED, RM thu hồi -> CANCELLED).</p>
 */
@Data
public class HrStatusUpdateRequest {
    /**
     * Chỉ nhận các giá trị nằm trong CHECK constraint chk_hrq_status của bảng
     * hiring_request: PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED.
     * Trước đây còn cho phép 'INPROGRESS' — giá trị này KHÔNG có trong constraint
     * nên khi HR chọn "Đang tuyển" thì SQL Server báo lỗi 547. Bỏ INPROGRESS,
     * giữ nguyên schema.
     */
    @NotBlank
    @Pattern(regexp = "FULFILLED|CANCELLED", message = "status không hợp lệ")
    private String status;
}
