package com.g105.prms_backend.model.dto.leave;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-08 AF-02 — approval still succeeds when the leave overlaps confirmed
 * assignments, but the response carries a warning referencing the affected
 * assignment(s) for RM to review.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveDecisionResponse {

    private LeaveRequestDto request;
    private String warning;
    private List<AffectedAssignment> affectedAssignments;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AffectedAssignment {
        private Long assignmentId;
        private String projectName;
        private java.time.LocalDate startDate;
        private java.time.LocalDate endDate;
        private Integer allocationPercent;
    }
}
