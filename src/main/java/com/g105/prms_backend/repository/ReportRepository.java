package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Report;

/**
 * Truy vấn các báo cáo đã được sinh ra trong hệ thống, xếp mới nhất lên trước
 * cho màn hình danh sách báo cáo.
 */
public interface ReportRepository extends JpaRepository<Report, Long> {
    List<Report> findAllByOrderByCreatedAtDesc();
}
