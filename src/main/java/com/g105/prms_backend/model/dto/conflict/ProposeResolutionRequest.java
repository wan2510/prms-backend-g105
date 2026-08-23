package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Đề xuất một cách giải quyết cho conflict case, do RESOURCE_MANAGER /
 * PROJECT_MANAGER / TEAM_LEAD / DIRECTOR gửi lên.
 *
 * <p>Bước trong luồng: chỉ thực hiện được khi RM đã phân tích và vụ việc đang ở
 * trạng thái ANALYSING. Phương án tạo ra mang responseStatus Pending, sau đó các
 * bên bỏ phiếu (CastVoteRequest) hoặc phản hồi (RespondProposalRequest).</p>
 *
 * <p>Endpoint: POST /api/conflicts/{id}/proposals.</p>
 */
@Data
public class ProposeResolutionRequest {
    /**
     * Bắt buộc vì đây là "loại phương án" (giảm % phân bổ, đổi người, dời lịch...);
     * service dùng chính giá trị này làm mã danh mục resolve_way khi ghi phiếu bầu.
     */
    @NotBlank
    String optionType;
    /** Diễn giải chi tiết; phần phản hồi ngược của PM/TL sẽ được nối thêm vào cuối trường này. */
    String description;
}
