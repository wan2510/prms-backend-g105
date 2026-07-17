package com.g105.prms_backend.model.dto.requirement;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HiringRequestDto {
    private Long id;
    private String jobPositionName;
    private String jobLevelName;
    /** UC-49 BR-01 / UC-51 detail: required skillsets of the request. */
    private java.util.List<String> requiredSkillNames;
    private int quantity;
    private String reason;
    // PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED | INPROGRESS
    private String status;
    private String requestedByName;
    private String approvedByDirectorName;
    private String decisionReason;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
