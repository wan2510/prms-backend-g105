package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Milestone;

/**
 * SCR-29 / UC-21 — Milestone theo project (chưa xoá mềm).
 *
 * Các mốc tiến độ do PM khai báo cho dự án mình sở hữu; sắp xếp theo ngày bắt đầu
 * tăng dần để dựng đúng thứ tự trên timeline dự án.
 */
public interface MilestoneRepository extends JpaRepository<Milestone, Long> {

    List<Milestone> findByProject_ProjectIdAndDeletedFalseOrderByStartDateAsc(Long projectId);
}
