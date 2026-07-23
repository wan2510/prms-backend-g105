package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Task;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(Long projectId);

    List<Task> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);

    /** SCR-28 — Director xem read-only toàn bộ task (chưa xoá mềm). */
    List<Task> findByDeletedFalseOrderByCreatedAtDesc();

    /** SCR-53 — bảng "Synced data": task đã liên kết work item Azure. */
    List<Task> findByAzureWorkItemIdNotNullAndDeletedFalseOrderByUpdatedAtDesc();
}
