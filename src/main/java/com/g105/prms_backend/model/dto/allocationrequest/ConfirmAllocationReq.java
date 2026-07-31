package com.g105.prms_backend.model.dto.allocationrequest;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * SCR-48 — TL chọn ứng viên (trong team) và confirm → sinh allocation.
 *
 * <p>TEAM_LEAD gửi (FE → BE) ở bước giữa của luồng xin nhân sự: yêu cầu đang
 * SUBMITTED, TL đã xem tải của từng ứng viên và chốt một người, yêu cầu chuyển
 * sang REVIEWED để chờ PM duyệt. TL vẫn đổi được ứng viên khi yêu cầu còn
 * REVIEWED; allocation chỉ thực sự sinh ra khi PM duyệt.</p>
 *
 * <p>Endpoint: {@code POST /api/tl/allocation-requests/{id}/confirm} (yêu cầu
 * quyền TEAM_LEAD).</p>
 */
@Data
public class ConfirmAllocationReq {
    /** Bắt buộc: cả thao tác này chỉ có một ý nghĩa là "gửi người nào", thiếu
     *  ứng viên thì không có gì để PM duyệt. BE còn kiểm tra tiếp người này có
     *  trùng phân bổ trong cùng dự án và có vượt trần công suất hay không. */
    @NotNull(message = "Cần chọn ứng viên")
    private Integer candidateStaffId;
    /** Lý do TL chọn người này, được ghi vào review_note để PM đọc khi duyệt. */
    private String note;
}
