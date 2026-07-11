package com.g105.prms_backend.model.dto.conflict;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/* Staff tự báo cáo vấn đề workload/conflict của chính mình. */
@Data
public class RaiseConflictFlagRequest {
    // OverAllocation | ScheduleOverlap | SkillMismatch | LeaveConflict | Other 
    @NotBlank String conflictType;
    @NotBlank String description;
}