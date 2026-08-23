package com.g105.prms_backend.model.dto.task;

import java.math.BigDecimal;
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
    /**
     * PM sở hữu dự án — chính là người sẽ nhận task khi nhân viên bấm nộp.
     * Có tên ở đây để màn hình nói rõ "nộp cho ai" thay vì chỉ "nộp".
     */
    private String projectManagerName;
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

    // ── Khối lượng công việc (effort) ───────────────────────────────────
    // Nhân viên phải nhìn thấy phần công suất mà task đang chiếm của chính mình,
    // nếu không họ chỉ biết "có việc" mà không biết "bận bao nhiêu" và không có
    // cơ sở để phản hồi khi bị giao quá tay.

    /** Giờ kế hoạch PM đặt cho task — tử số của công thức effort. */
    private BigDecimal plannedHours;

    /**
     * Mức chiếm dụng MỖI NGÀY CÔNG của riêng task này, đơn vị phần trăm:
     * plannedHours / (số ngày công từ startDate đến dueDate × 8) × 100.
     * Backend tính sẵn qua EffortCalculationService để mọi màn hình đọc cùng một
     * con số; giao diện KHÔNG được tự tính lại từ plannedHours.
     */
    private BigDecimal effortPercent;

    /**
     * Task có đang được cộng vào tải của nhân sự hay không. False khi task đã ra
     * khỏi vòng đời hiệu lực (FULFILLED, CANCELLED) hoặc còn thiếu giờ kế hoạch /
     * ngày bắt đầu / hạn — lúc đó effortPercent chỉ mang tính tham khảo.
     */
    private boolean countedInWorkload;

    /**
     * Đỉnh tải theo ngày của người được giao task, trong cửa sổ kế hoạch mặc định
     * tính từ hôm nay. Giá trị GIỐNG NHAU trên mọi dòng của cùng một nhân sự — cố
     * ý lặp lại để màn hình hiển thị được tổng tải mà không phải gọi thêm API, và
     * để không role nào phải tự cộng dồn effortPercent (cộng dồn sẽ sai vì các
     * task không trùng ngày nhau).
     */
    private BigDecimal staffPeakUtilizationPercent;
}
