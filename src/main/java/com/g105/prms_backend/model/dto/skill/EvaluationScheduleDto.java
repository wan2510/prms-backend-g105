package com.g105.prms_backend.model.dto.skill;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** UC-15/42 — evaluation schedule row: staff, TL, proposed time, scope, status. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvaluationScheduleDto {

    private Long id;
    private Long skillRequestId;
    private String skillName;

    private Integer staffId;
    private String staffName;

    private Integer teamLeadId;
    private String teamLeadName;

    private OffsetDateTime proposedTime;
    private String scope;
    private String status;
    private String declineReason;
    private OffsetDateTime respondedAt;
    private OffsetDateTime createdAt;
}
