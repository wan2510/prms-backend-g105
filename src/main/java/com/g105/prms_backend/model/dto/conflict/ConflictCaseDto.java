package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
public class ConflictCaseDto {
    Long caseId;
    String affectedStaffName;
    Integer affectedStaffId;
    String conflictType;
    List<String> involvedProjects;
    String status;
    OffsetDateTime detectedAt;
    String rmAnalysis;
    BigDecimal currentAllocationPercent;
    List<ProposalDto> proposals;
}
