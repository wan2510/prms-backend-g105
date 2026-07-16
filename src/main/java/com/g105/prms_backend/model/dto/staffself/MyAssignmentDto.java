package com.g105.prms_backend.model.dto.staffself;

import java.math.BigDecimal;
import java.time.LocalDate;


import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MyAssignmentDto {

    Long assignmentId;
    String projectName;
    BigDecimal allocationPercent;
    LocalDate startDate;
    LocalDate endDate;
    String status;  // Proposed | Confirmed | Active | Completed | Cancelled
}
