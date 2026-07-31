package com.g105.prms_backend.model.dto.profile;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO đầu vào cho bước người dùng tự sửa hồ sơ của chính mình, qua endpoint
 * {@code PUT /api/profile/me}. Mọi vai trò đã đăng nhập đều gọi được và chỉ tác
 * động lên tài khoản của chính người gọi (lấy từ JWT).
 *
 * <p>Cố ý chỉ có duy nhất email: các thông tin nhân sự khác (họ tên, team, chức
 * danh, cấp bậc, skillset) do HR quản lý, người dùng không được tự đổi. Muốn
 * sửa chúng phải đi qua luồng của HR.
 */
@Data
public class UpdateProfileRequest {
    /**
     * Email mới của tài khoản. Bắt buộc và phải đúng định dạng vì email là kênh
     * liên lạc/định danh tài khoản; service còn kiểm tra email chưa bị tài khoản
     * khác dùng và trả về lỗi xung đột nếu trùng.
     */
    @NotBlank @Email String email;
}