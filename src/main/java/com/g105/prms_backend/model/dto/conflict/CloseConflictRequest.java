package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Lệnh kết thúc một conflict case, do RESOURCE_MANAGER gửi lên.
 *
 * <p>Bước cuối của luồng xử lý xung đột: sau khi các bên đã đề xuất và bỏ phiếu,
 * RM chốt lại — hoặc đóng vụ việc, hoặc đẩy lên DIRECTOR.</p>
 *
 * <p>Endpoint: POST /api/conflicts/{id}/close — chỉ RESOURCE_MANAGER.</p>
 */
@Data
public class CloseConflictRequest {

    /**
     * Chỉ chấp nhận RESOLVE (đóng vụ việc, case chuyển sang CLOSED) hoặc
     * ESCALATE (case chuyển sang RAISING để lập escalation case cho DIRECTOR).
     * Giá trị khác bị service từ chối.
     */
    @NotBlank
    String action;
    // (Đã bỏ "force/cưỡng chế" theo yêu cầu BA: RM chỉ đóng được khi mọi phương án
    //  đã có phản hồi và — với xung đột quá tải — tải thực tế đã ≤ ngưỡng.)
}
