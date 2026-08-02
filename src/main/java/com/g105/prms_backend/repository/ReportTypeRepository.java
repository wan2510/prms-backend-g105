package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ReportType;

import java.util.List;
/**
 * Truy vấn danh mục loại báo cáo (report type) do ADMIN quản lý — quyết định
 * người dùng được chọn xuất những loại báo cáo nào.
 */
public interface ReportTypeRepository extends JpaRepository<ReportType, Integer> {
    List<ReportType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    /** Số mục còn bật — hiển thị trên thẻ thống kê danh mục ở màn quản trị. */
    long countByActiveTrue();
}
