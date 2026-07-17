package com.g105.prms_backend.model.dto.leave;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** UC-07 row shape: requester, leave period, status, reason (SCR-03/08). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveRequestDto {

    private Long id;
    private Integer staffId;
    private String staffName;
    private String teamName;

    private String type;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private String status;

    private String decisionReason;
    private String decidedByName;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
