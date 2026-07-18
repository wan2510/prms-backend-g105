package com.g105.prms_backend.model.dto.task;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateTaskRequest {

    @Size(max = 300)
    private String title;

    @Size(max = 2000)
    private String description;

    /** TODO | DOING | DONE. */
    private String status;

    private Integer assignedStaffId;

    /** Nếu true → đẩy thay đổi title/status sang Azure work item đã liên kết. */
    private boolean syncToAzure;
}
