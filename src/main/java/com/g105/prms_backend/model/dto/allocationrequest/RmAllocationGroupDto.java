package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * Màn RM xử lý một NHÓM yêu cầu nguồn lực (các yêu cầu con của cùng một lần PM
 * tạo, chia sẻ {@code groupId}). Thay cho việc RM xử lý rời từng bản ghi 1-người,
 * DTO này gom cả nhóm thành:
 *
 * <ul>
 *   <li>{@link PositionBucket} — theo dõi SỐ LƯỢNG TUYỂN cho từng Vị trí/Cấp bậc:
 *       requested / approved / inReview (đã có ứng viên chờ RM) / rejected /
 *       remaining. Đây là phần B.11/B.12 yêu cầu.</li>
 *   <li>{@link Candidate} — "giỏ thẻ ứng viên": các yêu cầu con đang REVIEWED (TL
 *       đã gửi người, chờ RM nhận/từ chối). Mỗi thẻ mang đủ thông tin để RM quyết
 *       định: tên, team, TL gửi, dự án/task, vị trí/cấp, timeline, tải hiện tại và
 *       tải dự kiến sau khi phân bổ.</li>
 * </ul>
 *
 * RM tick chọn thẻ nào thì gọi accept cho đúng yêu cầu con đó (requestId); thẻ
 * không chọn thì decline kèm lý do → trả về TL. Nhờ mỗi thẻ là một yêu cầu con
 * độc lập, RM duyệt một phần (2/5) chạy tự nhiên, không cần tách/gộp gì thêm.
 */
@Data
@Builder
public class RmAllocationGroupDto {

    private Long groupId;
    private Long projectId;
    private String projectName;
    /** PM đứng tên nhóm yêu cầu. */
    private String requestedByName;
    private OffsetDateTime createdAt;

    /**
     * Yêu cầu con được RM bấm vào (điểm neo). Mang đủ trạng thái + thông tin để trang
     * chi tiết RM biết đang ở bước nào (PENDING → duyệt yêu cầu / REVIEWED → xử lý
     * giỏ ứng viên) mà không cần thêm một API GET-by-id riêng.
     */
    private AllocationRequestDto anchor;

    /** Theo dõi số lượng tuyển cho từng Vị trí/Cấp bậc trong nhóm. */
    private List<PositionBucket> positions;

    /** Giỏ thẻ ứng viên: các yêu cầu con đang chờ RM quyết định (REVIEWED). */
    private List<Candidate> candidates;

    @Data
    @Builder
    public static class PositionBucket {
        private Integer jobPositionId;
        private String jobPositionName;
        private Integer jobLevelId;
        private String jobLevelName;
        /** Tổng số người PM yêu cầu cho vị trí này (số bản ghi con). */
        private int requested;
        /** Đã phân bổ (ALLOCATED). */
        private int approved;
        /** Đã có ứng viên TL gửi, đang chờ RM (REVIEWED). */
        private int inReview;
        /** RM đã từ chối cả yêu cầu (CANCELLED). */
        private int rejected;
        /** Còn thiếu = requested − approved − rejected. */
        private int remaining;
    }

    @Data
    @Builder
    public static class Candidate {
        /** Id yêu cầu con — để RM gọi accept/decline đúng người. */
        private Long requestId;
        private Integer staffId;
        private String fullName;
        private String employeeCode;
        /** Team (phòng ban) của ứng viên. */
        private String teamName;
        /** TL đã gửi ứng viên này lên. */
        private String sentByTlName;
        private String jobPositionName;
        private String jobLevelName;
        private String projectName;
        private String taskTitle;
        private LocalDate startDate;
        private LocalDate endDate;
        /** Đỉnh tải theo ngày đang bị chiếm trong khoảng yêu cầu. */
        private BigDecimal usedPercent;
        /** Tải dự kiến sau khi nhận thêm yêu cầu này. */
        private BigDecimal projectedPercent;
        /** false = vượt trần công suất (vẫn nhận được, sẽ sinh xung đột). */
        private boolean available;
        /** true = trùng phân bổ cùng dự án → không nhận được. */
        private boolean hardBlocked;
        private String blockReason;
        private String status;
    }
}
