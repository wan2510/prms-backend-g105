package com.g105.prms_backend.model.dto.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateTaskRequest {

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotBlank(message = "Tiêu đề task là bắt buộc")
    @Size(max = 300)
    private String title;

    @Size(max = 2000)
    private String description;

    /** TODO | DOING | DONE — mặc định TODO. */
    private String status;

    private Integer assignedStaffId;

    /** Nếu true và project có azureDevOpsProjectId + Azure đã cấu hình → tạo work item. */
    private boolean syncToAzure;
}
