package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Data;

/**
 * SCR-47 — PM từ chối ứng viên mà TL đã gửi.
 * Yêu cầu quay lại trạng thái SUBMITTED để TL chọn người khác;
 * {@code reason} được ghi vào review_note để TL biết vì sao bị từ chối.
 *
 * <p>PROJECT_MANAGER gửi (FE → BE) ở bước cuối của luồng xin nhân sự, khi yêu
 * cầu đang REVIEWED. Đây là nhánh ngược của việc duyệt: không sinh allocation,
 * yêu cầu quay về hàng đợi của TL thay vì bị đóng lại, nên cùng một yêu cầu có
 * thể qua lại nhiều vòng cho tới khi PM chấp nhận một ứng viên. Chỉ PM đã tạo
 * yêu cầu mới được từ chối.</p>
 *
 * <p>Endpoint: {@code POST /api/pm/allocation-requests/{id}/reject} (yêu cầu
 * quyền PROJECT_MANAGER; body là tuỳ chọn).</p>
 */
@Data
public class RejectAllocationReq {
    /** Lý do từ chối. Là thông tin duy nhất TL nhận được để chọn người khác cho
     *  đúng, ví dụ ứng viên đã nằm trong chính dự án này hoặc không đủ kỹ năng. */
    private String reason;
}
