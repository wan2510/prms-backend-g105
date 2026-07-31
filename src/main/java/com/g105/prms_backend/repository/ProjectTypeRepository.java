package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ProjectType;

import java.util.List;
/**
 * Truy vấn danh mục loại dự án (project type) do ADMIN quản lý.
 * Mục đã tắt (active = false) được giữ lại cho dự án cũ nhưng không hiện khi tạo mới.
 */
public interface ProjectTypeRepository extends JpaRepository<ProjectType, Integer> {
    List<ProjectType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    /** Số mục còn bật — hiển thị trên thẻ thống kê danh mục ở màn quản trị. */
    long countByActiveTrue();
}
