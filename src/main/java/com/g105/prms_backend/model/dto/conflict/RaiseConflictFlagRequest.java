package com.g105.prms_backend.model.dto.conflict;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/* Staff tự báo cáo vấn đề workload/conflict của chính mình. */
@Data
public class RaiseConflictFlagRequest {
    // OVER_ALLOCATION | SCHEDULE_OVERLAP | SKILL_GAP | LEAVE_CONFLICT | OTHER
    @NotBlank String conflictType;
    @NotBlank String description;
}