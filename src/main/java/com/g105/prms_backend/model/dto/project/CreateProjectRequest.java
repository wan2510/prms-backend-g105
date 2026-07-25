package com.g105.prms_backend.model.dto.project;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateProjectRequest {

    @NotBlank(message = "Tên dự án là bắt buộc")
    @Size(max = 250)
    private String projectName;

    /** ACTIVE | COMPLETED | CANCELLED — mặc định ACTIVE. */
    private String status;

    /** Id dự án Azure DevOps để liên kết/đồng bộ (tuỳ chọn). */
    @Size(max = 200)
    private String azureDevopsProjectId;

    /** true (mặc định) = PM tạo dự án thì hệ thống tạo LUÔN project trên Azure DevOps. */
    private Boolean createAzureProject;

    private LocalDate startDate;
    private LocalDate endDate;
}
