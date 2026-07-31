package com.g105.prms_backend.model.dto.requirement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * Body do DIRECTOR gửi khi duyệt ngân sách cho một yêu cầu tuyển dụng.
 *
 * <p>Vị trí trong luồng: bước thứ hai của luồng tuyển dụng, ngay sau khi RM tạo
 * yêu cầu. Endpoint {@code PATCH /api/hiring-requirements/{id}/decision}, chỉ
 * role DIRECTOR gọi được. Chỉ yêu cầu đang PENDING mới quyết định được; nếu đã
 * có quyết định trước đó service trả 409. Sau khi APPROVED thì HR mới được cập
 * nhật tiến độ tuyển.</p>
 */
@Data
public class HiringDecisionRequest {
    /**
     * Chỉ chấp nhận đúng hai giá trị APPROVED / REJECTED vì chuỗi này được ghi
     * thẳng vào cột status của hiring_request, giá trị lạ sẽ vi phạm CHECK
     * constraint của bảng.
     */
    @NotBlank
    @Pattern(regexp = "APPROVED|REJECTED", message = "decision phải là APPROVED hoặc REJECTED")
    private String decision;

    /** Lý do quyết định (nhất là khi từ chối) — lưu vào decision_reason và ghi kèm audit log. */
    private String reason;
}
