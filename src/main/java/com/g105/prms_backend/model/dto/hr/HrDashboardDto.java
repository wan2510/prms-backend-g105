package com.g105.prms_backend.model.dto.hr;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-39 BR-01 — HR dashboard widgets: "staffing and skill-request summary",
 * computed live (no batch/cache).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrDashboardDto {

    // Staffing summary
    private long totalStaff;
    private long activeStaff;
    private long inactiveStaff;
    private Map<String, Long> staffByStatus;
    private long newStaffThisMonth;

    // Skill-request summary
    private long openSkillRequests;
    private long pendingSkillRequests;
    private long reviewedAwaitingHrDecision;

    // Recruitment handover (UC-50/51: approved requests await HR action)
    private long hiringAwaitingHrAction;

    // Leave visibility (staff currently on approved leave today)
    private long staffOnLeaveToday;
}
