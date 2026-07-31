package com.g105.prms_backend.model.dto.conflict;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Staff tự báo cáo vấn đề workload/conflict của chính mình.
 *
 * <p>Người gửi: STAFF (vụ việc luôn gắn với chính nhân viên đang đăng nhập, không
 * cho khai báo hộ người khác). Đây là lối vào thứ hai của luồng xung đột, bên
 * cạnh việc hệ thống tự phát hiện khi phân bổ vượt ngưỡng.</p>
 *
 * <p>Bước trong luồng: conflict case được tạo ở trạng thái DETECTED (mô tả được
 * gắn tiền tố đánh dấu là do nhân viên tự báo), ghi audit log, rồi chờ RM phân tích.</p>
 *
 * <p>Endpoint: POST /api/conflicts/raise-flag — chỉ STAFF.</p>
 */
@Data
public class RaiseConflictFlagRequest {
    // OVER_ALLOCATION | SCHEDULE_OVERLAP | SKILL_MISMATCH | LEAVE_CONFLICT | OTHER
    // Service không báo lỗi khi giá trị nằm ngoài danh sách trên mà tự quy về OTHER,
    // để nhân viên vẫn báo cáo được thay vì bị chặn ở bước nhập liệu.
    @NotBlank String conflictType;
    @NotBlank String description;
}