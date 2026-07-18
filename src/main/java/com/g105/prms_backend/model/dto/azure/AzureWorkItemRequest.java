package com.g105.prms_backend.model.dto.azure;

import lombok.Data;

/** Payload tạo/cập nhật Work Item trên Azure DevOps. */
@Data
public class AzureWorkItemRequest {
    /** Ví dụ: "Task", "Bug", "User Story". Mặc định "Task" khi tạo mới nếu null. */
    private String workItemType;
    private String title;
    private String description;
    /** Trạng thái Azure, ví dụ: "To Do", "Doing", "Done" (dùng khi update). */
    private String state;
}
