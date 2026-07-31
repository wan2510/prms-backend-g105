package com.g105.prms_backend.model.dto.admin;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * SCR-07 Edit Account Dialog — hiện chỉ cho đổi Role (các thao tác khác là endpoint riêng).
 *
 * <p>ADMIN gửi (FE → BE) ở bước phân quyền tài khoản. Đổi role làm thay đổi
 * toàn bộ những gì người dùng đó được phép làm trong các luồng nghiệp vụ, nên
 * đây là thao tác riêng biệt và được ghi nhật ký.</p>
 *
 * <p>Endpoint: {@code PUT /api/admin/accounts/{id}} (yêu cầu quyền ADMIN).</p>
 */
@Data
public class UpdateAccountRequest {
    /**
     * role.code: ADMIN | DIRECTOR | HR | RESOURCE_MANAGER | PROJECT_MANAGER | TEAM_LEAD | STAFF.
     * Bắt buộc có giá trị: một tài khoản không role thì mọi kiểm tra quyền đều
     * trượt và người dùng bị kẹt không dùng được chức năng nào.
     */
    @NotBlank
    private String roleCode;
}
