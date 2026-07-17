package com.g105.prms_backend.model.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** Khớp payload rmService.js: { action: 'APPROVE' | 'REJECT', reviewNote? } */
@Data
public class ReviewReportRequest {
    @NotBlank
    @Pattern(regexp = "APPROVE|REJECT")
    private String action;

    private String reviewNote;
}
