package com.g105.prms_backend.model.dto.profile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO đầu vào cho bước người dùng tự đổi mật khẩu của chính mình, qua endpoint
 * {@code POST /api/profile/change-password}.
 *
 * <p>Ai gửi: bất kỳ vai trò nào đã đăng nhập (ADMIN, DIRECTOR, HR, RM, PM, TL,
 * STAFF) — endpoint profile không giới hạn theo role vì ai cũng có quyền với hồ
 * sơ của mình. Tài khoản bị tác động được lấy từ JWT, không truyền trong body,
 * nên không thể dùng DTO này để đổi mật khẩu người khác (việc đó thuộc ADMIN
 * qua chức năng quản trị tài khoản).
 */
@Data
public class ChangePasswordRequest {

    /**
     * Mật khẩu hiện tại, bắt buộc để xác thực lại chính chủ: service đối chiếu
     * với hash đang lưu và từ chối nếu sai, tránh việc ai đó mượn phiên đăng
     * nhập bỏ ngỏ để chiếm tài khoản.
     */
    @NotBlank
    String currentPassword;
    /** Mật khẩu mới; tối thiểu 6 ký tự theo quy định độ mạnh tối thiểu của hệ thống. */
    @NotBlank
    @Size(min = 6, message = "Mật khẩu mới phải có ít nhất 6 ký tự")
    String newPassword;
}
