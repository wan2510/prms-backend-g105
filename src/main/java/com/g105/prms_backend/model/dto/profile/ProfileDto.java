package com.g105.prms_backend.model.dto.profile;

import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-02 step 3 — read-only personal information, job level, job position,
 * skillset(s), role and current assignment summary (SCR-02).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileDto {

    private Integer staffId;
    private String employeeCode;
    private String fullName;
    private String email;
    private String username;
    private String phone;
    private String team;
    private String contractType;
    private LocalDate joinDate;
    private String systemRole;
    private String status;

    // UC-02: job info + skills (read-only; editable only by HR via SCR-07)
    private String jobPositionName;
    private String jobLevelName;
    private List<String> skillNames;

    // UC-02: current assignment summary
    private List<AssignmentSummary> currentAssignments;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentSummary {
        private Long assignmentId;
        private String projectName;
        private Integer allocationPercent;
        private LocalDate startDate;
        private LocalDate endDate;
        private String status;
    }
}
