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
}
