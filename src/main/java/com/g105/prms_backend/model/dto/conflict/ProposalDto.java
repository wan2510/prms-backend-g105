package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class ProposalDto {

    UUID proposalId;
    String resolutionType;
    String description;
    String status;
    OffsetDateTime proposedAt;
    String counterComment;
}
