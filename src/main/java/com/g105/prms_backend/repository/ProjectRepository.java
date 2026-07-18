package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.g105.prms_backend.model.entity.Project;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    /** FT-29 — dự án do một PM sở hữu (chưa xoá mềm), mới nhất trước. */
    List<Project> findByOwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);
}
