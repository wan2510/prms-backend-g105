package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * DTO hiển thị yêu cầu nguồn lực (SCR-47/48).
 *
 * <p>Bản chiếu đọc của một allocation request, đi một chiều BE → FE và được
 * dùng chung cho CẢ HAI phía của luồng xin nhân sự:</p>
 * <ul>
 *   <li>PROJECT_MANAGER: xem danh sách yêu cầu mình đã tạo và theo dõi yêu cầu
 *       chạy tới đâu; cũng chính là kết quả trả về sau khi tạo, huỷ, duyệt hoặc
 *       từ chối ứng viên.</li>
 *   <li>TEAM_LEAD: xem các yêu cầu được giao cho mình để chọn ứng viên; cũng là
 *       kết quả trả về sau khi gửi ứng viên hoặc báo xung đột.</li>
 * </ul>
 *
 * <p>Vị trí trong luồng: PM tạo (SUBMITTED) → TL chọn người (REVIEWED) → PM
 * duyệt (ALLOCATED) hoặc từ chối (quay lại SUBMITTED để TL chọn người khác).</p>
 *
 * <p>Endpoint: {@code GET|POST /api/pm/allocation-requests},
 * {@code POST /api/pm/allocation-requests/{id}/cancel|approve|reject}
 * (quyền PROJECT_MANAGER); {@code GET /api/tl/allocation-requests},
 * {@code POST /api/tl/allocation-requests/{id}/confirm|raise-conflict}
 * (quyền TEAM_LEAD).</p>
 */
@Data
@Builder
public class AllocationRequestDto {
    private Long id;
    private Long projectId;
    private String projectName;

    /** Timeline dự án — để TL/PM đối chiếu khoảng thời gian yêu cầu có lệch không. */
    private LocalDate projectStartDate;
    private LocalDate projectEndDate;

    private Long taskId;
    private String taskTitle;

    /** Timeline task (nếu yêu cầu gắn với 1 task cụ thể). */
    private LocalDate taskStartDate;
    private LocalDate taskDueDate;

    /** PM đã tạo yêu cầu — chỉ PM này được huỷ/duyệt/từ chối yêu cầu đó. */
    private String requestedByName;
    /** Ứng viên TL đã gửi lên. Còn null khi yêu cầu chưa được TL xử lý; có giá
     *  trị từ lúc REVIEWED và là người sẽ được sinh allocation nếu PM duyệt. */
    private Integer requestedStaffId;
    private String requestedStaffName;

    /** TL phụ trách yêu cầu (PM chỉ định lúc tạo, hoặc TL đã xử lý). */
    private Integer assignedTlStaffId;
    private String reviewedByTlName;

    private String jobPositionName;
    private String jobLevelName;
    /** Kỹ năng bắt buộc của vị trí — TL đối chiếu với skillset của nhân viên
     *  trong team để lọc ứng viên phù hợp. */
    private List<String> requiredSkillNames;
    /** Số người cần. Vì mỗi yêu cầu khi tạo đã được tách thành từng dòng một
     *  người, giá trị ở đây thường là 1. */
    private Integer quantity;
    /** % công suất mà yêu cầu này chiếm của ứng viên, dùng để tính xem cộng vào
     *  tải hiện có có vượt trần 100% hay không. */
    private BigDecimal effortPercent;
    private LocalDate startDate;
    private LocalDate endDate;
    /**
     * Trạng thái trong luồng: SUBMITTED (PM đã gửi, chờ TL chọn người — PM còn
     * sửa/huỷ được), REVIEWED (TL đã gửi ứng viên, chờ PM duyệt), ALLOCATED (PM
     * đã duyệt và hệ thống đã sinh allocation), cùng các trạng thái kết thúc
     * khác. FE dựa vào đây để quyết định bày nút nào cho từng vai trò.
     */
    private String status;
    /** Ghi chú của PM khi tạo yêu cầu — mô tả thêm nhu cầu cho TL hiểu. */
    private String requestNote;
    /** Ghi chú hai chiều ở bước xét duyệt: TL ghi khi gửi ứng viên, và bị ghi đè
     *  bằng lý do của PM khi PM từ chối, để TL biết vì sao phải chọn người khác. */
    private String reviewNote;
    /** Conflict case sinh ra khi TL không đáp ứng được nhân sự; khác null nghĩa
     *  là yêu cầu đang được xử lý ở luồng xung đột nguồn lực. */
    private Long conflictId;
    private OffsetDateTime createdAt;
}
