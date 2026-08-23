package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.JobPosition;

import java.util.List;
/**
 * Truy vấn danh mục vị trí công việc (job position) do ADMIN quản lý.
 * Mục đã tắt (active = false) vẫn giữ lại để không hỏng dữ liệu cũ, nhưng không
 * còn hiện trong dropdown chọn vị trí khi tạo yêu cầu nhân sự hay tuyển dụng.
 */
public interface JobPositionRepository extends JpaRepository<JobPosition, Integer> {
    List<JobPosition> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
