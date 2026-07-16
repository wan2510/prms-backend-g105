package com.g105.prms_backend.model.dto.requirement;

import java.time.LocalDate;
import java.util.List;

import lombok.Data;

/**
 * DB-SYNC NOTE: the underlying entity is now HiringRequest (table hiring_request),
 * not the old ResourcePlan (no matching table). hiring_request has no project_id,
 * title, priority or planned-date columns; those values are preserved by folding
 * them into `reason` (see ResourceRequirementService) instead of being dropped
 * silently. jobPositionId is a NEW field (hiring_request.job_position_id is
 * NOT NULL) - the old DTO had no equivalent, so callers must now supply it.
 */
@Data
public class CreateResourceRequirementRequest {
    private String title;
    private Long projectId;          // kept for reference only; no column to persist it against
    private Integer jobPositionId;    // NEW - required by hiring_request.job_position_id
    private LocalDate neededBy;
    private int headcount;
    private String justification;
    private String priority; // HIGH, MEDIUM, LOW
    private List<SkillRequestDto> skills;

    @Data
    public static class SkillRequestDto {
        private String skillName;
        private String level;
        private int quantity;
    }
}
