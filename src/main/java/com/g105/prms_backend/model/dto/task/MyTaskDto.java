package com.g105.prms_backend.model.dto.task;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.Builder;
import lombok.Data;

/**
 * Task hiển thị trên màn Timesheet (workflow xác nhận hoàn thành).
 * Dùng chung cho Staff ("Timesheet của tôi") và PM ("Duyệt task nộp về").
 *
 * <p>Ai nhận và ở bước nào:</p>
 * <ul>
 *   <li>Người thực thi (mọi role đã đăng nhập, dữ liệu tự giới hạn về chính
 *       mình): {@code GET /api/staff/my-tasks}, và là kết quả trả về của hai
 *       bước nhận việc ({@code POST /api/staff/tasks/{id}/accept}) và nộp việc
 *       ({@code .../confirm}).</li>
 *   <li>PM ở bước duyệt: {@code GET /api/pm/timesheet-tasks} và
 *       {@code POST /api/pm/tasks/{id}/review}.</li>
 *   <li>Người duyệt khác (RM/TL/HR/DIRECTOR) khi cần xem tải công việc của một
 *       nhân viên trước lúc quyết định: {@code GET /api/rm/staff/{staffId}/tasks}.</li>
 * </ul>
 */
@Data
@Builder
public class MyTaskDto {
    private Long taskId;
    private String title;
    private String description;
    /**
     * Trạng thái quyết định nút nào hiện ra cho người thực thi: PENDING thì
     * hiện "Nhận việc"; RECEIVED và REQUESTING thì hiện "Nộp"; SUBMITTED là
     * đang chờ PM duyệt nên chỉ xem; FULFILLED là đã được duyệt xong.
     * REQUESTING chính là trường hợp bị PM trả lại, phải làm tiếp rồi nộp lại.
     */
    private String status;
    private Long projectId;
    private String projectName;
    private Long milestoneId;
    private String milestoneName;
    private LocalDate startDate;
    /** Hạn hoàn thành; dùng để nhân viên biết việc nào cần làm trước. */
    private LocalDate dueDate;
    /** Độ ưu tiên do PM đặt, chỉ để sắp xếp/hiển thị chứ không ràng buộc luồng duyệt. */
    private String priority;
    private Integer assignedStaffId;
    private String assignedStaffName;
    /** Lý do PM từ chối (khi status = REQUESTING) — hiển thị lại cho Staff. */
    private String reviewNote;
    private OffsetDateTime createdAt;
}
