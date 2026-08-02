package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Skillset;

import java.util.List;
/**
 * Truy vấn danh mục kỹ năng (skillset) do ADMIN quản lý — nguồn dữ liệu cho hồ sơ
 * kỹ năng nhân viên, bộ lọc tìm ứng viên và yêu cầu cập nhật kỹ năng.
 */
public interface SkillsetRepository extends JpaRepository<Skillset, Integer> {
    List<Skillset> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
