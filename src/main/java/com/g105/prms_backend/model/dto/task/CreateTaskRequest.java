package com.g105.prms_backend.model.dto.task;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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

    /**
     * Ngày bắt đầu làm task. Bắt buộc vì cùng với {@link #dueDate} nó xác định số
     * ngày công dùng làm mẫu số khi quy giờ kế hoạch ra mức chiếm dụng mỗi ngày.
     */
    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    private LocalDate startDate;

    /** Hạn hoàn thành; phải bằng hoặc sau ngày bắt đầu. */
    @NotNull(message = "Hạn hoàn thành là bắt buộc")
    private LocalDate dueDate;

    /**
     * Tổng số giờ kế hoạch để làm xong task này.
     *
     * <p>Bắt buộc, vì task thiếu giờ kế hoạch sẽ đóng góp 0% vào tải của nhân sự —
     * bảng điều khiển báo người đó rảnh, xung đột không được phát hiện và toàn bộ
     * việc hoạch định nguồn lực mất ý nghĩa.
     *
     * <p>Trần 9999,99 khớp với cột DECIMAL(6,2) trong CSDL.
     */
    @NotNull(message = "Số giờ kế hoạch là bắt buộc")
    @DecimalMin(value = "0.01", message = "Số giờ kế hoạch phải lớn hơn 0")
    @DecimalMax(value = "9999.99", message = "Số giờ kế hoạch quá lớn")
    private BigDecimal plannedHours;

    /** BF-03: kỹ năng yêu cầu (id danh mục SkillSet, tuỳ chọn). */
    private Integer requiredSkillId;

    /** BF-03: cấp bậc yêu cầu (id danh mục JobLevel, tuỳ chọn). */
    private Integer jobLevelId;

    /** ProjectMilestone (tuỳ chọn) để gắn task vào — thuộc cùng dự án. */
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
