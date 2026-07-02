package com.g105.prms_backend.model.dto.assignment;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Data;

@Data
public class UpdateAssignmentRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal allocationPercent;
}