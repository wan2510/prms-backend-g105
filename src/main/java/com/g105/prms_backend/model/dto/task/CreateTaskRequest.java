package com.g105.prms_backend.model.dto.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body do PROJECT_MANAGER gửi khi tạo một công việc mới trong dự án của mình:
 * {@code POST /api/pm/tasks} (controller khóa role PROJECT_MANAGER ở mức class).
 *
 * <p>Vị trí trong luồng: bước mở đầu của luồng công việc. Task sinh ra ở trạng
 * thái PENDING; từ đó nhân viên được giao sẽ nhận việc, nộp lại khi xong và PM
 * duyệt — các bước sau đều chuyển trạng thái tự động, không có endpoint đổi
 * trạng thái thủ công.</p>
 */
@Data
public class CreateTaskRequest {

    /** Bắt buộc: mọi task đều phải thuộc một dự án, và PM chỉ tạo được trong dự án mình sở hữu. */
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /** Bắt buộc: đây là thứ nhân viên nhìn thấy trong danh sách việc của mình. */
    @NotBlank(message = "Tiêu đề task là bắt buộc")
    @Size(max = 300)
    private String title;

    /** Mô tả chi tiết yêu cầu; giới hạn độ dài theo cột trong DB. */
    @Size(max = 2000)
    private String description;

    /**
     * Trạng thái khởi tạo; để trống là bình thường vì task mới luôn bắt đầu ở
     * PENDING (chờ nhân viên nhận). Giá trị nằm ngoài danh sách bên dưới sẽ bị
     * từ chối để không vi phạm CHECK constraint của bảng task.
     *
     * PENDING | RECEIVED | REQUESTING | CHECKED | SUBMITTED | FULFILLED | CANCELLED
     *  — mặc định PENDING (khớp chk_task_status). */
    private String status;

    /** Nhân viên được giao; chỉ chọn được người đã được duyệt phân bổ vào đúng dự án này. */
    private Integer assignedStaffId;

    /** Milestone (tuỳ chọn) để gắn task vào — thuộc cùng dự án. */
    private Long milestoneId;

    /** Scope item (tuỳ chọn) để gắn task vào — thuộc cùng dự án. */
    private Long scopeId;

    /**
     * Cờ bật đồng bộ sang Azure DevOps ngay khi tạo. Để false khi chỉ muốn quản
     * lý công việc trong PRMS; bật true mà dự án chưa liên kết Azure thì việc
     * đồng bộ đơn giản là không xảy ra.
     *
     * Nếu true và project có azureDevOpsProjectId + Azure đã cấu hình → tạo work item. */
    private boolean syncToAzure;
}
