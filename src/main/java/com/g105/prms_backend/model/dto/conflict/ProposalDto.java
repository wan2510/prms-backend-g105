package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.time.OffsetDateTime;

@Data
@Builder
public class ProposalDto {
    Long proposalId;
    String optionType;
    String description;
    String proposedByName;
    String responseStatus;   // Pending | Accepted | Rejected | Superseded
    String respondedByName;
    OffsetDateTime respondedAt;
    OffsetDateTime createdAt;

    // SCR-36 — vote tally trên phương án này
    int approveCount;
    int rejectCount;
    int voteCount;
    /** Vote của user hiện tại trên phương án: APPROVE | REJECT | null (chưa vote). */
    String myVote;
}
