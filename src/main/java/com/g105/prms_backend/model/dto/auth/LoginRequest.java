package com.g105.prms_backend.model.dto.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Thông tin đăng nhập do người dùng ở BẤT KỲ vai trò nào gửi lên (FE → BE).
 *
 * <p>Dùng ở bước vào hệ thống, trước mọi luồng nghiệp vụ: kết quả là JWT xác
 * định người dùng là ai và thuộc vai trò nào, từ đó quyết định họ được gọi
 * những endpoint nào về sau.</p>
 *
 * <p>Endpoint: {@code POST /api/auth/login} — endpoint công khai, không yêu cầu
 * xác thực trước.</p>
 */
@Data
public class LoginRequest {
    /** Bắt buộc: chặn ngay ở tầng nhập liệu để không tốn một lượt truy vấn và
     *  một lần đếm đăng nhập sai cho dữ liệu rỗng. */
    @NotBlank(message = "Username không được để trống")
    private String username;

    /** Bắt buộc, và cố tình không giới hạn độ dài tối đa để không lộ thông tin
     *  về quy tắc mật khẩu; mọi sai lệch đều trả về cùng một thông báo chung. */
    @NotBlank(message = "Password không được để trống")
    private String password;
}