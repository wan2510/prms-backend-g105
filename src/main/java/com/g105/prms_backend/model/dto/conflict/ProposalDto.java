package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.time.OffsetDateTime;

/**
 * Một phương án giải quyết xung đột (ResolutionProposal) mà Backend trả về, luôn
 * nằm lồng trong {@link ConflictCaseDto}.
 *
 * <p>Người nhận: các bên tham gia xử lý vụ việc (RM, PM, TL, DIRECTOR; HR xem).
 * Bước trong luồng: sau khi RM chuyển vụ việc sang ANALYSING, mỗi bên đề xuất một
 * phương án; những bên còn lại bỏ phiếu (vote) hoặc phản hồi chấp nhận/từ chối.
 * Kết quả kiểm phiếu ở đây là căn cứ để RM đóng vụ việc hay đẩy lên DIRECTOR.</p>
 */
@Data
@Builder
public class ProposalDto {
    Long proposalId;
    /** Kiểu phương án (Resolution Type), cũng chính là mã dùng để tra danh mục resolve_way khi bỏ phiếu. */
    String optionType;
    String description;
    String proposedByName;
    /**
     * Kết quả phản hồi chính thức của PM/TL với phương án. Khác với vote: đây là
     * quyết định của bên chịu ảnh hưởng, còn vote chỉ là biểu quyết đồng thuận.
     */
    String responseStatus;   // Pending | Accepted | Rejected | Superseded
    String respondedByName;
    OffsetDateTime respondedAt;
    OffsetDateTime createdAt;

    // SCR-36 — vote tally trên phương án này
    // Service đếm từ bảng vote và quy đổi từ vựng DB (AGREE/DISAGREE/ABSTAIN)
    // sang từ vựng giao diện: approveCount = số phiếu AGREE, rejectCount = số
    // phiếu DISAGREE, còn voteCount là tổng phiếu nên có thể lớn hơn tổng hai số
    // trên khi có phiếu ABSTAIN.
    int approveCount;
    int rejectCount;
    int voteCount;
    /** Vote của user hiện tại trên phương án: APPROVE | REJECT | null (chưa vote). */
    String myVote;
}
