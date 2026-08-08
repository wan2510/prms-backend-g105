package com.g105.prms_backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.Account;

/**
 * Truy vấn tài khoản đăng nhập (user account) — dùng cho xác thực/phân quyền và
 * cho màn quản lý tài khoản của ADMIN. Account là nơi lưu vai trò, còn hồ sơ
 * nhân sự nằm ở Staff; tài khoản của người ngoài danh sách nhân sự có thể
 * không gắn staff nào.
 *
 * Ba query tra cứu đầu tiên đều JOIN FETCH ua.role vì ngay sau khi nạp tài khoản,
 * luồng đăng nhập phải đọc mã vai trò để dựng authority — nếu để lazy sẽ nổ
 * LazyInitializationException khi session đã đóng.
 */
public interface UserAccountRepository extends JpaRepository<Account, Integer> {

    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role WHERE ua.username = :username AND ua.deleted = false")
    Optional<Account> findByUsernameAndDeletedFalse(@Param("username") String username);

    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role WHERE ua.email = :email AND ua.deleted = false")
    Optional<Account> findByEmailAndDeletedFalse(@Param("email") String email);

    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role WHERE ua.staff.staffId = :staffId AND ua.deleted = false")
    Optional<Account> findByStaff_StaffIdAndDeletedFalse(@Param("staffId") Integer staffId);

    /**
     * Tài khoản đang ở một trạng thái nào đó và không đổi gì kể từ mốc cutoff.
     * Dùng để tự mở khoá các tài khoản LOCKED đã quá hạn khoá: cutoff là "bây giờ
     * trừ thời gian khoá", nên bản ghi trả về là những tài khoản bị khoá đủ lâu.
     * Mốc so sánh là updatedAt, tức mọi thao tác sửa tài khoản đều làm gia hạn.
     */
    List<Account> findByStatusAndUpdatedAtBefore(String status, OffsetDateTime cutoff);

    /** SCR-06 — Account List (Admin): toàn bộ tài khoản chưa xoá mềm, kèm role + staff. */
    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role LEFT JOIN FETCH ua.staff "
            + "WHERE ua.deleted = false ORDER BY ua.createdAt DESC")
    List<Account> findAllWithRoleAndStaff();

    /**
     * SCR-06/07 BR — đếm Admin đang ACTIVE (chặn gỡ Admin cuối cùng).
     *
     * Gọi trước khi đổi vai trò, khoá hoặc xoá một tài khoản ADMIN: nếu kết quả
     * bằng 1 thì đó là quản trị viên duy nhất còn dùng được, không cho phép thao
     * tác vì hệ thống sẽ mất lối vào phần quản trị.
     */
    long countByRole_CodeAndStatusAndDeletedFalse(String roleCode, String status);

    /**
     * FT-22 — người nhận thông báo theo vai trò (RM, DIRECTOR, HR...).
     *
     * Gửi cho MỌI tài khoản còn dùng được của vai trò đó: docs chỉ nói "notifies RM"
     * chứ không chỉ định RM nào, và bỏ sót một người là mất thông tin nghiệp vụ.
     * Lọc sẵn status ACTIVE để không đẩy thông báo vào tài khoản đã khoá/nghỉ.
     */
    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role "
            + "WHERE ua.role.code = :roleCode AND ua.status = :status AND ua.deleted = false")
    List<Account> findActiveByRoleCode(@Param("roleCode") String roleCode,
                                       @Param("status") String status);

    /**
     * UC-13 — accounts created within a date range ("Newly Created" filter for
     * the new-staff export), joined with their staff profile.
     *
     * Khoảng thời gian là nửa mở [from, to) nên bên gọi truyền mốc đầu ngày và đầu
     * ngày kế tiếp là bao trọn ngày cuối. LEFT JOIN FETCH ua.staff vì tài khoản có
     * thể chưa gắn hồ sơ nhân sự, dùng INNER sẽ âm thầm bỏ sót các tài khoản đó.
     */
    @Query("SELECT ua FROM Account ua JOIN FETCH ua.role LEFT JOIN FETCH ua.staff "
            + "WHERE ua.deleted = false AND ua.createdAt >= :from AND ua.createdAt < :to "
            + "ORDER BY ua.createdAt DESC")
    List<Account> findCreatedBetween(@Param("from") OffsetDateTime from,
                                         @Param("to") OffsetDateTime to);
}