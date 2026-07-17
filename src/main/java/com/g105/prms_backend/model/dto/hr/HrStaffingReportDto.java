package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * FT-57 / UC-40 — on-demand HR report: staffing changes (new hires,
 * resignations), recruitment status and training/evaluation activity for a
 * chosen period. Computed live by the backend (single source of truth).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrStaffingReportDto {

    private LocalDate fromDate;
    private LocalDate toDate;

    private long newHiresCount;
    private long resignationsCount;

    /** Hiring requests created in the period, grouped by status. */
    private Map<String, Long> recruitmentByStatus;

    /** Training/evaluation summary line (completed skill evaluations in period). */
    private String trainingNote;

    private List<StaffChange> newHires;
    private List<StaffChange> resignations;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffChange {
        private Integer staffId;
        private String fullName;
        private String team;
        /** activeFrom for new hires, activeTo for resignations (ISO date). */
        private LocalDate date;
    }
}
