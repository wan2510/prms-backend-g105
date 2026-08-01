package com.g105.prms_backend.model.dto.assignment;



import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Payload thay người trên một phân công đã tồn tại: giữ nguyên dự án, khoảng
 * thời gian và phần trăm công suất, chỉ đổi sang nhân sự khác.
 *
 * <p>RESOURCE_MANAGER gửi (FE → BE). Dùng ở bước xử lý hậu quả chứ không phải
 * bước phân bổ ban đầu: một nhân sự nghỉ phép dài, bị quá tải hay được điều
 * chuyển, RM thay người vào đúng chỗ đó thay vì huỷ phân công rồi bắt PM làm
 * lại toàn bộ yêu cầu nguồn lực từ đầu. Đây cũng là một trong các cách hiện
 * thực hoá phương án đã chốt của một conflict case.</p>
 *
 * <p>Endpoint: {@code POST /api/assignments/{assignmentId}/substitute} — cả
 * controller yêu cầu quyền RESOURCE_MANAGER vì đây là can thiệp trực tiếp vào
 * cấu trúc phân công.</p>
 */
@Data
public class SubstituteAssignmentRequest {
    /** Bắt buộc: phân công không thể tồn tại mà không gắn với ai, thiếu người
     *  thay thì thao tác này không có nội dung. */
    @NotNull(message = "Mã nhân sự mới không được để trống")
    private Integer newStaffId;
    /** Lý do thay người do RM ghi, phục vụ giải trình về sau. */
    private String reason;
}