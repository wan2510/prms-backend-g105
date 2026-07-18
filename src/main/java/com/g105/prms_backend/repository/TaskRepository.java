package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Task;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(Long projectId);

    List<Task> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);
}
