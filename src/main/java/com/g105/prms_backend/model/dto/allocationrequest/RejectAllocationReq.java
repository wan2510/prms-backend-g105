package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Data;

/**
 * SCR-47 — PM từ chối ứng viên mà TL đã gửi.
 * Yêu cầu quay lại trạng thái SUBMITTED để TL chọn người khác;
 * {@code reason} được ghi vào review_note để TL biết vì sao bị từ chối.
 */
@Data
public class RejectAllocationReq {
    private String reason;
}
