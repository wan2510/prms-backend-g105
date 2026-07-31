package com.g105.prms_backend.model.dto.task;

import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * DTO chỉ đọc mô tả một task dưới GÓC NHÌN QUẢN LÝ của PM.
 *
 * <p>Ai nhận: PROJECT_MANAGER (task thuộc dự án mình sở hữu) và DIRECTOR (chỉ
 * xem). Dùng ở màn quản lý công việc: {@code GET /api/pm/tasks} (lọc theo dự án
 * hoặc milestone), đồng thời là kết quả trả về khi tạo/sửa task, khi đồng bộ
 * sang Azure và khi kéo work item từ Azure về.</p>
 *
 * <p>Khác với {@code MyTaskDto} (góc nhìn của người thực thi): bản này có thêm
 * thông tin gắn kết kế hoạch (milestone, scope) và tình trạng đồng bộ Azure,
 * nhưng không kèm hạn hoàn thành/độ ưu tiên.</p>
 */
@Data
@Builder
public class TaskDto {
    private Long taskId;
    private Long projectId;
    private String projectName;
    private String title;
    private String description;
    /**
     * Trạng thái theo vòng đời công việc: PENDING (PM vừa giao, chờ nhận) ->
     * RECEIVED (nhân viên đã nhận) -> SUBMITTED (nhân viên nộp, chờ PM duyệt) ->
     * FULFILLED (PM duyệt, xong việc); REQUESTING là bị PM trả lại kèm lý do để
     * làm tiếp rồi nộp lại. CHECKED và CANCELLED nằm trong ràng buộc của bảng
     * nhưng không sinh ra từ luồng nhận/nộp/duyệt.
     */
    private String status;
    /** Null khi task chưa giao cho ai. */
    private Integer assignedStaffId;
    private String assignedStaffName;
    /** Mốc kế hoạch mà task thuộc về; null nếu task không gắn milestone nào. */
    private Long milestoneId;
    private String milestoneName;
    /** Hạng mục phạm vi công việc mà task phục vụ; null nếu không gắn. */
    private Long scopeId;
    private String scopeDescription;
    /** Lý do PM từ chối (khi status = REQUESTING) — PM xem lại ở màn Task Management. */
    private String reviewNote;
    /** Id work item bên Azure DevOps; null khi task chỉ tồn tại trong PRMS. */
    private Long azureWorkItemId;
    /** Tình trạng liên kết với Azure: NOT_SYNCED khi mới tạo, SYNCED sau khi đẩy/kéo thành công. */
    private String azureSyncStatus;
    private OffsetDateTime createdAt;
}
