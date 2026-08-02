package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-36 Vote mode — bầu Approve/Reject trên một phương án.
 *
 * <p>Lá phiếu do RESOURCE_MANAGER / PROJECT_MANAGER / TEAM_LEAD / DIRECTOR gửi lên
 * khi bỏ phiếu cho một phương án giải quyết xung đột (ResolutionProposal).</p>
 *
 * <p>Bước trong luồng: conflict case đã được RM phân tích, các bên đã đề xuất
 * phương án; đây là bước biểu quyết để biết phương án nào được đồng thuận.
 * Nếu không thống nhất, RM sẽ đẩy vụ việc lên DIRECTOR (escalation case).</p>
 *
 * <p>Endpoint: POST /api/conflicts/proposals/{proposalId}/vote. Service chặn bỏ
 * phiếu khi conflict đã kết thúc (CLOSED/RAISING) và chặn bầu 2 lần cùng phương án.</p>
 */
@Data
public class CastVoteRequest {
    /**
     * Chỉ nhận đúng 2 giá trị của giao diện: APPROVE hoặc REJECT. Service ánh xạ
     * sang từ vựng lưu trong DB (AGREE/DISAGREE/ABSTAIN theo ràng buộc CHECK
     * chk_vote_decision), nên giá trị lạ phải bị chặn ngay từ tầng validation.
     */
    @NotBlank
    @Pattern(regexp = "APPROVE|REJECT", message = "decision phải là APPROVE hoặc REJECT")
    String decision;

    /** Lý do kèm phiếu bầu (tuỳ chọn); giới hạn 300 ký tự theo độ dài cột trong DB. */
    @Size(max = 300)
    String comment;
}
