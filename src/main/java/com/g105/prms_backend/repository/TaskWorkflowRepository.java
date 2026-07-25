package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Task;

/**
 * Repository riêng cho workflow xác nhận hoàn thành task (màn Timesheet).
 * Tách khỏi TaskRepository để không đụng vào file đang được chỉnh song song.
 * Spring Data cho phép nhiều repository trên cùng một entity.
 */
public interface TaskWorkflowRepository extends JpaRepository<Task, Long> {

    /** Task được giao cho một Staff — "Timesheet của tôi". */
    List<Task> findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer staffId);

    /** Task của các nhân sự thuộc team do một Team Lead phụ trách — "Duyệt Timesheet". */
    List<Task> findByAssignedStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer teamLeadStaffId);
}
