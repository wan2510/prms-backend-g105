package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ProjectScope;

/** SCR-29 / UC-22 — Scope item theo project (chưa xoá mềm). */
public interface ProjectScopeRepository extends JpaRepository<ProjectScope, Long> {

    List<ProjectScope> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtAsc(Long projectId);
}
