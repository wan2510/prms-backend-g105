package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.JobLevel;

import java.util.List;
/**
 * Truy vấn danh mục cấp bậc công việc (job level) do ADMIN quản lý.
 * Danh mục này được tham chiếu khi PM ghi yêu cầu nhân sự và khi lọc kho nguồn lực.
 */
public interface JobLevelRepository extends JpaRepository<JobLevel, Integer> {
    List<JobLevel> findAllByOrderBySortOrderAsc();
    boolean existsByCode(String code);
}
