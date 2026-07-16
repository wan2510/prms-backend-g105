package com.g105.prms_backend.model.dto.escalation;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.List;

@Data @Builder public class EscalationDto {
    Long escalationId;
    Long conflictCaseId;
    String affectedStaffName;
    String submittedByName;
    List<String> involvedProjects;
    String finalAnalysis;
    String recommendedOption;
    String conflictDescription;
    String directorDecision;
    OffsetDateTime createdAt;
    OffsetDateTime decidedAt;
    String status;
}
