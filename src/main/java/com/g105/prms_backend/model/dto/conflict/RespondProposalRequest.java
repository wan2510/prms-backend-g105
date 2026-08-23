package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Phản hồi của bên chịu ảnh hưởng đối với một phương án giải quyết xung đột.
 *
 * <p>Người gửi: PROJECT_MANAGER hoặc TEAM_LEAD của dự án/team liên quan.
 * Bước trong luồng: sau khi phương án được đề xuất (responseStatus = Pending),
 * PM/TL chốt chấp nhận hay từ chối; RM dựa vào đó để đóng vụ việc. Thao tác bị
 * khoá khi vụ việc đã đẩy lên DIRECTOR (RAISING) hoặc đã CLOSED.</p>
 *
 * <p>Endpoint: PATCH /api/conflicts/{caseId}/proposals/{proposalId}/respond.</p>
 */
@Data
public class RespondProposalRequest {
    /**
     * "Accept" (không phân biệt hoa thường) đưa phương án sang Accepted; mọi giá
     * trị khác đều bị coi là từ chối, nên bắt buộc phải điền để tránh từ chối nhầm.
     */
    @NotBlank
    String action; // Accept | Reject
    /** Ý kiến/đề nghị ngược lại; nếu có, service nối vào cuối phần mô tả của phương án. */
    String counterComment;
}
