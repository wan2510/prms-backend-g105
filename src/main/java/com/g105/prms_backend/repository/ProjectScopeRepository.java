package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ProjectScope;

/**
 * SCR-29 / UC-22 — Scope item theo project (chưa xoá mềm).
 *
 * Các hạng mục phạm vi công việc PM khai báo cho dự án; giữ nguyên thứ tự nhập
 * (theo createdAt tăng dần) vì người dùng đọc scope theo trình tự đã viết ra.
 */
public interface ProjectScopeRepository extends JpaRepository<ProjectScope, Long> {

    List<ProjectScope> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtAsc(Long projectId);
}
