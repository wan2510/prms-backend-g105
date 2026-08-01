package com.g105.prms_backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.SystemConfig;

/**
 * SCR-53 — bảng cấu hình singleton row (luôn đọc/ghi dòng đầu tiên).
 *
 * Cấu hình toàn hệ thống do ADMIN chỉnh. Bảng cố ý chỉ chứa một dòng, nhưng DB
 * không có ràng buộc ép điều đó, nên quy ước lấy dòng có configId nhỏ nhất để
 * mọi nơi đọc cùng một bản ghi kể cả khi lỡ tồn tại dòng thừa.
 */
public interface SystemConfigRepository extends JpaRepository<SystemConfig, Integer> {

    Optional<SystemConfig> findTopByOrderByConfigIdAsc();
}
