package com.g105.prms_backend.model.dto.escalation;
import jakarta.validation.constraints.NotBlank; import lombok.Data;
/**
 * Báo cáo đã thực thi phán quyết của giám đốc, do RESOURCE_MANAGER gửi lên.
 *
 * <p>Bước cuối của luồng escalation: chỉ gọi được khi Director đã ghi quyết định.
 * Sau lệnh này escalation case chuyển sang CLOSED và conflict case gốc cũng được
 * đóng theo, đồng thời ghi audit log.</p>
 *
 * <p>Endpoint: POST /api/escalations/{id}/implement — chỉ RESOURCE_MANAGER.</p>
 */
@Data public class ImplementRequest {
    /**
     * Ghi chú RM đã làm gì để thực hiện phán quyết (điều chỉnh phân bổ, đổi người...);
     * bắt buộc để lưu vết lý do đóng vụ việc, được ghi vào phần diễn giải của hồ sơ.
     */
    @NotBlank String implementationNotes; }
