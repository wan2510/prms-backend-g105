package com.g105.prms_backend.model.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * Khớp payload rmService.js: { action: 'APPROVE' | 'REJECT', reviewNote? }
 *
 * <p>DTO đầu vào cho bước cấp trên xử lý một báo cáo đã gửi, qua endpoint
 * {@code PATCH /api/reports/{id}/review}. Endpoint chỉ mở cho
 * RESOURCE_MANAGER, và chỉ báo cáo còn ở trạng thái đã gửi mới xử lý được —
 * báo cáo đã quyết định rồi sẽ bị từ chối với lỗi xung đột trạng thái.
 */
@Data
public class ReviewReportRequest {
    /**
     * Quyết định của người duyệt, giới hạn cứng ở APPROVE hoặc REJECT ngay tại
     * tầng DTO. Lưu ý ánh xạ xuống DB: APPROVE ghi trạng thái RECEIVED, còn
     * REJECT ghi ARCHIVED (không có trạng thái 'REJECTED' trong DB).
     */
    @NotBlank
    @Pattern(regexp = "APPROVE|REJECT")
    private String action;

    /**
     * Nhận xét kèm quyết định; không bắt buộc, nhưng là kênh duy nhất để người
     * lập báo cáo biết lý do khi bị từ chối. Nội dung được ghi kèm vào audit log.
     */
    private String reviewNote;
}
