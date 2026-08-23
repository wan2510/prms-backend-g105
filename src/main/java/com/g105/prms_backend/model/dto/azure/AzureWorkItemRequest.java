package com.g105.prms_backend.model.dto.azure;

import lombok.Data;

/**
 * Payload tạo/cập nhật Work Item trên Azure DevOps.
 *
 * <p>PROJECT_MANAGER gửi (FE → BE → Azure DevOps). Dùng ở bước PM đẩy công việc
 * của dự án sang hệ thống theo dõi bên ngoài, hoặc cập nhật lại trạng thái/nội
 * dung của một work item đã có.</p>
 *
 * <p>Endpoint: {@code POST /api/pm/azure/projects/{project}/work-items} (tạo
 * mới) và {@code PATCH /api/pm/azure/work-items/{id}} (cập nhật) — quyền
 * PROJECT_MANAGER.</p>
 *
 * <p>Không field nào bắt buộc ở tầng validation vì cùng một DTO phục vụ cả tạo
 * mới lẫn cập nhật từng phần; phía Azure DevOps mới là nơi kiểm tra dữ liệu
 * hợp lệ cuối cùng.</p>
 */
@Data
public class AzureWorkItemRequest {
    /** Ví dụ: "Task", "Bug", "User Story". Mặc định "Task" khi tạo mới nếu null. */
    private String workItemType;
    private String title;
    private String description;
    /** Trạng thái Azure, ví dụ: "To Do", "Doing", "Done" (dùng khi update). */
    private String state;
}
