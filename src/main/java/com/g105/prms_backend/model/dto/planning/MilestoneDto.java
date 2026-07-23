package com.g105.prms_backend.model.dto.planning;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCR-29 / UC-21 — Milestone row. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneDto {
    private Long milestoneId;
    private Long projectId;
    private String projectName;
    private String name;
    private LocalDate startDate;
    private LocalDate endDate;
    private String description;
    /** PLANNED | IN_PROGRESS | COMPLETED | CANCELLED. */
    private String status;
    private OffsetDateTime createdAt;
}
