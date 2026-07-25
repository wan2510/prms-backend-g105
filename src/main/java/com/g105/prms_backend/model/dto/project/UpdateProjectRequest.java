package com.g105.prms_backend.model.dto.project;

import java.time.LocalDate;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProjectRequest {

    @Size(max = 250)
    private String projectName;

    /** ACTIVE | COMPLETED | CANCELLED. */
    private String status;

    @Size(max = 200)
    private String azureDevopsProjectId;

    private LocalDate startDate;
    private LocalDate endDate;
}
