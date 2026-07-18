package com.g105.prms_backend.model.dto.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TimesheetDto {
    private Long timesheetId;
    private Integer staffId;
    private String staffName;
    private Long projectId;
    private String projectName;
    private LocalDate workDate;
    private BigDecimal loggedHours;
    private String note;
    /** SUBMITTED | APPROVED | REJECTED. */
    private String status;
    private String rejectReason;
    private String reviewedByName;
    private OffsetDateTime reviewedAt;
    private OffsetDateTime createdAt;
}
