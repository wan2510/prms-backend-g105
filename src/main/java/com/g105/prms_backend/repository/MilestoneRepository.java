package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Milestone;

/** SCR-29 / UC-21 — Milestone theo project (chưa xoá mềm). */
public interface MilestoneRepository extends JpaRepository<Milestone, Long> {

    List<Milestone> findByProject_ProjectIdAndDeletedFalseOrderByStartDateAsc(Long projectId);
}
