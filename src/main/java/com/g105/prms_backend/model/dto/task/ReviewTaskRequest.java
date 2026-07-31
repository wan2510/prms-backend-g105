package com.g105.prms_backend.model.dto.task;

import lombok.Data;

/**
 * PM duyệt/từ chối xác nhận hoàn thành task (màn Duyệt Timesheet).
 *
 * <p>Ai gửi: PROJECT_MANAGER, qua {@code POST /api/pm/tasks/{id}/review}. Ngoài
 * ràng buộc role, service còn kiểm tra người gọi đúng là PM sở hữu dự án chứa
 * task. Trước đây bước này do TL duyệt nên tuyến đường cũ nằm ở /api/tl/**;
 * nay đã chuyển hẳn cho PM vì PM là người ra đề bài.</p>
 *
 * <p>Vị trí trong luồng: bước CUỐI của một task — chỉ áp dụng cho task đang ở
 * trạng thái SUBMITTED (nhân viên đã nộp). Duyệt còn kéo theo tác dụng phụ:
 * các phân bổ gắn với task được giải phóng nên công suất của nhân viên được
 * trả lại.</p>
 */
@Data
public class ReviewTaskRequest {
    /**
     * Chỉ nhận APPROVE hoặc REJECT (không phân biệt hoa thường), giá trị khác
     * trả 400. APPROVE đưa task về FULFILLED và xóa ghi chú từ chối cũ;
     * REJECT đưa task về REQUESTING để nhân viên làm tiếp rồi nộp lại.
     */
    private String decision;
    /** Bắt buộc khi REJECT (thiếu thì trả 400) vì nhân viên cần biết phải sửa gì trước khi nộp lại. */
    private String reason;
}
