package com.g105.prms_backend.model.dto.azure;

import lombok.Builder;
import lombok.Data;

/**
 * Một Work Item (task) trên Azure DevOps.
 *
 * <p>BE → FE, PROJECT_MANAGER nhận. Dùng ở bước PM đối chiếu công việc giữa
 * PRMS và Azure DevOps: xem danh sách work item của một project, và cũng là kết
 * quả trả về ngay sau khi PM tạo mới hoặc cập nhật một work item.</p>
 *
 * <p>Endpoint: {@code GET|POST /api/pm/azure/projects/{project}/work-items},
 * {@code PATCH /api/pm/azure/work-items/{id}} (quyền PROJECT_MANAGER).</p>
 */
@Data
@Builder
public class AzureWorkItemDto {
    /** Id do Azure DevOps quản lý, không phải taskId trong PRMS. */
    private Long id;
    private String title;
    /** Trạng thái theo quy ước của Azure (ví dụ "To Do", "Doing", "Done") — khác
     *  hệ trạng thái task của PRMS nên không được dùng thay thế cho nhau. */
    private String state;
    /** Loại work item bên Azure: Task, Bug, User Story... */
    private String workItemType;
    /** Người được giao ở phía Azure, dạng chuỗi hiển thị; không đảm bảo khớp với
     *  hồ sơ nhân sự nào trong PRMS. */
    private String assignedTo;
}
