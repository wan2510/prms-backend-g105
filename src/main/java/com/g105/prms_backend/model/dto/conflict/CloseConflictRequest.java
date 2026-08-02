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
    /**
     * Cho phép đóng vụ việc dù vẫn còn đề xuất ở trạng thái Pending chưa ai phản hồi.
     * Mặc định false để tránh đóng nhầm khi các bên còn đang thương lượng; giá trị
     * cờ này được ghi lại trong audit log.
     */
    boolean force;
}
