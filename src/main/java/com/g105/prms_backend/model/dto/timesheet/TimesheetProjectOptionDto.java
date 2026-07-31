package com.g105.prms_backend.model.dto.timesheet;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Dropdown dự án Staff được phép ghi timesheet (lấy từ assignment của họ).
 *
 * <p>Ai nhận: STAFF, qua {@code GET /api/timesheets/my-projects}. Dùng ở bước
 * chuẩn bị chấm công, trước khi gửi {@link CreateTimesheetRequest}.</p>
 *
 * <p>Danh sách cố tình chỉ gồm dự án mà nhân viên đã được phân công, khớp đúng
 * ràng buộc mà service áp khi tạo timesheet — nhờ vậy người dùng không chọn
 * phải dự án sẽ bị từ chối.</p>
 */
@Data
@AllArgsConstructor
public class TimesheetProjectOptionDto {
    private Long projectId;
    private String projectName;
}
