package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Task;

/**
 * Repository riêng cho workflow xác nhận hoàn thành task (màn Timesheet).
 * Tách khỏi TaskRepository để không đụng vào file đang được chỉnh song song.
 * Spring Data cho phép nhiều repository trên cùng một entity.
 *
 * Phục vụ hai đầu của luồng chấm công: Staff nộp tiến độ task, PM xác nhận hoàn thành.
 */
public interface TaskWorkflowRepository extends JpaRepository<Task, Long> {

    /** Task được giao cho một Staff — "Timesheet của tôi". */
    List<Task> findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer staffId);

    /**
     * Task thuộc các dự án do một PM sở hữu — "Duyệt task nộp về".
     * PM (không phải TL) là người duyệt task vì PM ra đề bài và hiểu task rõ nhất;
     * TL chỉ đề xuất nhân sự lên cho PM duyệt (BF Allocation).
     */
    List<Task> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);
}
