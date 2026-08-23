package com.g105.prms_backend.repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.AuditLog;

import java.time.OffsetDateTime;
/**
 * Truy vấn nhật ký hệ thống (audit log) cho màn hình quản trị của ADMIN.
 * Bảng này chỉ ghi thêm, không sửa/xoá, nên không có cờ xoá mềm như các bảng nghiệp vụ.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Page<AuditLog> findAllByOrderByTimestampDesc(Pageable pageable);

    /**
     * Đếm số bản ghi nhật ký trong một khoảng thời gian — widget "log hôm nay"
     * trên dashboard của ADMIN. Khoảng lấy nửa mở [start, end) nên bên gọi truyền
     * mốc đầu ngày và đầu ngày hôm sau; tự chọn múi giờ ở tầng service.
     *
     * @param start mốc bắt đầu, tính cả mốc này
     * @param end   mốc kết thúc, KHÔNG tính mốc này
     */
    @Query("SELECT COUNT(a) FROM AuditLog a WHERE a.timestamp >= :start AND a.timestamp < :end")
    long countToday(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);
}
