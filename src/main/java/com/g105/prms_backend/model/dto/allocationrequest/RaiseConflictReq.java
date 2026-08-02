package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Data;

/**
 * SCR-48 — TL không đáp ứng được nhân sự → raise conflict.
 *
 * <p>TEAM_LEAD gửi (FE → BE) ở nhánh rẽ của luồng xin nhân sự: thay vì chọn ứng
 * viên cho một yêu cầu đang SUBMITTED, TL báo rằng team không còn ai đáp ứng
 * được (hết người rảnh, không ai đủ kỹ năng, hoặc ai cũng đã kín công suất).
 * Yêu cầu chuyển sang luồng conflict case để RM/PM/TL đề xuất và bỏ phiếu cách
 * giải quyết, và nếu vẫn bế tắc thì đẩy lên DIRECTOR.</p>
 *
 * <p>Endpoint: {@code POST /api/tl/allocation-requests/{id}/raise-conflict}
 * (yêu cầu quyền TEAM_LEAD).</p>
 */
@Data
public class RaiseConflictReq {
    /** Lý do không đáp ứng được — đây là dữ liệu đầu vào chính để các bên bàn
     *  hướng xử lý, nên dù không bắt buộc về mặt kỹ thuật vẫn nên có nội dung. */
    private String note;
}
