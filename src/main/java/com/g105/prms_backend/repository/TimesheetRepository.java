package com.g105.prms_backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Timesheet;

public interface TimesheetRepository extends JpaRepository<Timesheet, Long> {

    /** Staff xem timesheet của chính mình. */
    List<Timesheet> findByStaff_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer staffId);

    /** TL duyệt: timesheet của thành viên trong team mình phụ trách. */
    List<Timesheet> findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer tlStaffId);

    /** PM duyệt: timesheet thuộc dự án mình sở hữu. */
    List<Timesheet> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer pmStaffId);

    /** GBR: tối đa 1 bản ghi / staff / project / ngày. */
    boolean existsByStaff_StaffIdAndProject_ProjectIdAndWorkDateAndDeletedFalse(
            Integer staffId, Long projectId, LocalDate workDate);
}
