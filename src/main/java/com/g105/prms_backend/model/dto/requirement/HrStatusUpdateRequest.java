package com.g105.prms_backend.model.dto.requirement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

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
