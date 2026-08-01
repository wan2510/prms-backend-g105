package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tài khoản đăng nhập. Map bảng `account`.
 *
 * <p>Tách bạch với {@link StaffMember}: hồ sơ nhân sự mô tả con người, còn
 * bản ghi này mô tả danh tính đăng nhập và quyền hạn. Quan hệ một-một qua cột
 * staff_id (unique) — mỗi nhân viên có tối đa một tài khoản. Quan hệ tới
 * {@link Role} quyết định người dùng thấy và làm được gì trong hệ thống.
 *
 * <p>Tài khoản do ADMIN tạo (hoặc sinh kèm khi HR nhập nhân sự), không có
 * luồng tự đăng ký. Xoá là xoá mềm qua {@link #deleted}.
 *
 * <p>Vòng đời trạng thái (AuthService, CustomUserDetailsService):
 * PENDING_ACTIVATION (chưa kích hoạt) → ACTIVE → LOCKED khi nhập sai mật khẩu
 * quá số lần cho phép; tài khoản LOCKED được ADMIN mở lại hoặc tự mở sau khi
 * hết thời gian khoá. DISABLED là tài khoản bị vô hiệu hoá. Chỉ ACTIVE mới
 * đăng nhập được.
 */
@Entity
@Table(name = "account")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "account_id")
    private Integer userId;

    /**
     * Nhân viên sở hữu tài khoản. Cho phép null để có thể tồn tại tài khoản
     * kỹ thuật/quản trị không gắn với hồ sơ nhân sự nào.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", unique = true)
    private StaffMember staff;

    /**
     * Vai trò duy nhất của tài khoản — hệ thống không hỗ trợ một người kiêm
     * nhiều vai trò. Code của Role được nạp thành authority "ROLE_" + code cho
     * các @PreAuthorize ở controller.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "username", nullable = false, unique = true, length = 100)
    private String username;

    @Column(name = "email", nullable = false, unique = true, length = 254)
    private String email;

    /** Mật khẩu đã băm, không bao giờ lưu bản rõ và không bao giờ trả ra API. */
    @Column(name = "password_hash", length = 512)
    private String passwordHash;

    /** ACTIVE | LOCKED | DISABLED | PENDING_ACTIVATION (hằng số ACCOUNT_* trong util/HrStatus). */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /**
     * Số lần đăng nhập sai liên tiếp. Vượt ngưỡng cấu hình thì tài khoản bị
     * chuyển sang LOCKED; đăng nhập thành công sẽ đặt lại về 0.
     */
    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    // Cần cho AuthService (auto-unlock theo thời gian khoá) - đã bị thiếu ở bản entity hiện tại.
    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    /** Cách xác thực; mặc định LOCAL (đăng nhập bằng mật khẩu lưu trong hệ thống). */
    @Column(name = "auth_method", nullable = false, length = 30)
    private String authMethod;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (authMethod == null) authMethod = "LOCAL";
    }
}
