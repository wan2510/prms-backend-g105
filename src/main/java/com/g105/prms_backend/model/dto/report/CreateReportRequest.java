package com.g105.prms_backend.model.dto.report;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CreateReportRequest {
    // report_type.code, vd: PROGRESS | RESOURCE_REQUEST | ISSUE
    @NotBlank
    private String typeCode;

    private Long projectId;

    @NotBlank
    private String summary;
}
