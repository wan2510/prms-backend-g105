package com.g105.prms_backend.model.dto.admin;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-06 Account List row — Username, Email, Role, Status, Lock State,
 * Last Login (FDS). fullName lấy từ staff profile liên kết (nếu có).
 *
 * <p>DTO một chiều BE → FE, chỉ ADMIN nhận. Dùng ở bước quản trị tài khoản:
 * mỗi phần tử là một dòng của bảng danh sách tài khoản, đồng thời là ảnh chụp
 * trạng thái tài khoản trả về ngay sau mỗi thao tác quản trị để FE cập nhật
 * lại dòng đó mà không phải gọi lại danh sách.</p>
 *
 * <p>Endpoint: {@code GET /api/admin/accounts}, {@code PUT /api/admin/accounts/{id}}
 * (đổi role), {@code PATCH /api/admin/accounts/{id}/lock},
 * {@code PATCH /api/admin/accounts/{id}/toggle-active} — cả controller yêu cầu
 * quyền ADMIN.</p>
 *
 * <p>Không bao giờ chứa password hash: đây là dữ liệu hiển thị, việc đặt lại
 * mật khẩu đi qua endpoint riêng và trả về mật khẩu tạm ở response khác.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountDto {
    private Integer userId;
    private String username;
    private String email;
    private String fullName;
    private String roleCode;
    private String roleName;
    /**
     * ACTIVE | LOCKED | DISABLED | PENDING_ACTIVATION (user_account.status).
     * Chuỗi trạng thái lấy nguyên văn từ DB; chỉ ACTIVE mới đăng nhập được,
     * LOCKED là bị khoá do đăng nhập sai nhiều lần hoặc do ADMIN khoá tay,
     * DISABLED là tài khoản bị vô hiệu hoá, PENDING_ACTIVATION là chưa kích hoạt.
     */
    private String status;
    /**
     * Lock State cột riêng theo FDS (status == LOCKED).
     * Cờ tính sẵn cho FE để hiển thị cột "Lock State" và bật/tắt nút mở khoá
     * mà không phải tự so chuỗi status — tránh việc FE hiểu sai khi thêm
     * trạng thái mới.
     */
    private boolean locked;
    private OffsetDateTime lastLoginAt;
    private OffsetDateTime createdAt;
}
