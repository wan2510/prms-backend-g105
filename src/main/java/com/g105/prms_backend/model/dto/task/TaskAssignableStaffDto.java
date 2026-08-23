package com.g105.prms_backend.model.dto.task;

import java.math.BigDecimal;

import lombok.Builder;
import lombok.Data;

/**
 * Một mục trong danh sách chọn "giao việc cho ai" ở màn tạo/sửa task.
 *
 * <p>Ai nhận: PROJECT_MANAGER, qua {@code GET /api/pm/tasks/assignable-staff?projectId=...}.
 * Dùng ở bước PM chuẩn bị giao việc, trước khi gửi CreateTaskRequest.</p>
 *
 * <p>Danh sách CỐ TÌNH bị thu hẹp: chỉ gồm nhân sự đã có phân bổ được duyệt vào
 * đúng dự án đó (TL đề xuất, PM duyệt), để không giao việc cho người chưa thuộc
 * dự án. Mỗi người chỉ xuất hiện một lần dù có nhiều bản ghi phân bổ.</p>
 *
 * SCR-30: ứng viên mà TL đã đề xuất và PM đã duyệt cho đúng project.
 */
@Data
@Builder
public class TaskAssignableStaffDto {
    private Integer staffId;
    private String fullName;
    /** % phân bổ của người này trong dự án, hiển thị để PM ước lượng còn dư sức làm hay không. */
    private BigDecimal allocationPercent;
}
