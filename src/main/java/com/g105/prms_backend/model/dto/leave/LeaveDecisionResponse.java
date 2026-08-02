package com.g105.prms_backend.model.dto.leave;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-08 AF-02 — approval still succeeds when the leave overlaps confirmed
 * assignments, but the response carries a warning referencing the affected
 * assignment(s) for RM to review.
 *
 * <p>DTO đầu ra mà backend trả về cho người duyệt ngay sau bước ra quyết định
 * ({@code PATCH /api/leave-requests/{id}/decision}). Không phải dữ liệu do
 * client gửi lên.
 *
 * <p>Đây là kết quả "duyệt kèm cảnh báo": hệ thống cố tình KHÔNG chặn cứng việc
 * duyệt nghỉ phép khi kỳ nghỉ đè lên phân công đang hiệu lực, mà vẫn duyệt
 * (trạng thái lưu trong DB là {@code 'ACCEPTED'}) rồi kèm theo cảnh báo và danh
 * sách phân công bị ảnh hưởng để RM rà soát. Trong trường hợp đó service còn
 * sinh thêm một conflict case để theo dõi tiếp.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveDecisionResponse {

    /** Đơn nghỉ phép sau khi đã cập nhật trạng thái, để UI hiển thị lại ngay. */
    private LeaveRequestDto request;

    /**
     * Cảnh báo dạng văn bản cho người duyệt, chỉ khác null khi đơn được duyệt
     * và tồn tại phân công trùng thời gian nghỉ. Null nghĩa là quyết định đã
     * ghi nhận trọn vẹn, không có gì cần rà soát thêm.
     */
    private String warning;

    /**
     * Các phân công bị kỳ nghỉ đè lên; rỗng khi từ chối đơn hoặc khi duyệt mà
     * không đụng phân công nào.
     */
    private List<AffectedAssignment> affectedAssignments;

    /**
     * Tóm tắt một phân công đang hiệu lực bị trùng thời gian với kỳ nghỉ vừa
     * được duyệt — đủ thông tin để RM biết dự án nào, trong khoảng nào và nhân
     * viên đang gánh bao nhiêu phần trăm công suất ở đó mà cân đối lại nguồn lực.
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AffectedAssignment {
        private Long assignmentId;
        private String projectName;
        private java.time.LocalDate startDate;
        private java.time.LocalDate endDate;

        /** Phần trăm công suất nhân viên đang được phân bổ cho phân công này. */
        private Integer allocationPercent;
    }
}
