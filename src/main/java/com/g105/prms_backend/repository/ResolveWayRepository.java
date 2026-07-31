package com.g105.prms_backend.repository;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ResolveWay;

/**
 * Truy vấn danh mục cách xử lý xung đột (resolve way) — bộ phương án chuẩn mà
 * người đề xuất chọn khi lập resolution proposal cho một conflict case.
 * Tra theo code vì code là mã nghiệp vụ ổn định, không phụ thuộc id tự tăng.
 */
public interface ResolveWayRepository extends JpaRepository<ResolveWay, Integer> {
    Optional<ResolveWay> findByCode(String code);
}
