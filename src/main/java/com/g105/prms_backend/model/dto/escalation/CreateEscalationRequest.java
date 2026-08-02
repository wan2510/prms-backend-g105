package com.g105.prms_backend.model.dto.escalation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Hồ sơ đẩy một vụ xung đột lên giám đốc, do RESOURCE_MANAGER gửi lên.
 *
 * <p>Bước trong luồng: khi các bên (RM/PM/TL) bỏ phiếu mà không thống nhất được
 * phương án, RM lập escalation case. Conflict case gốc được chuyển sang trạng thái
 * đã escalate, escalation case mới sinh ra ở trạng thái PENDING và nằm trong hàng
 * chờ quyết định của DIRECTOR.</p>
 *
 * <p>Endpoint: POST /api/escalations — chỉ RESOURCE_MANAGER.</p>
 */
@Data
public class CreateEscalationRequest {
    /** Vụ xung đột gốc cần đẩy lên; bắt buộc vì escalation case luôn gắn với một conflict case. */
    @NotNull Long conflictCaseId;
    /** Phương án RM khuyến nghị Director chọn — bắt buộc để Director có căn cứ quyết định nhanh. */
    @NotBlank String recommendedOption;
    /** Tổng kết phân tích của RM (tình trạng tải, các dự án liên quan, lý do không tự giải quyết được). */
    @NotBlank String finalAnalysis;
}
