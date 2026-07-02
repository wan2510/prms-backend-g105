package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ConflictCaseDto {

    UUID caseId;
    String affectedStaffName;
    UUID affectedStaffId;
    String conflictType;
    List<String> involvedProjects;
    String severity;
    String status;
    OffsetDateTime detectedAt;
    String rmAnalysis;
    BigDecimal currentAllocationPercent;
    List<ProposalDto> proposals;
}
