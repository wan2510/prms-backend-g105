package com.g105.prms_backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Timesheet;

/**
 * Truy vấn timesheet — bản ghi chấm công theo ngày của nhân sự trên từng dự án.
 * Ba lát cắt quyền xem: của chính mình (STAFF), của team mình (TEAM_LEAD) và của
 * dự án mình sở hữu (PROJECT_MANAGER). Trạng thái: SUBMITTED | APPROVED | REJECTED.
 */
public interface TimesheetRepository extends JpaRepository<Timesheet, Long> {

    /** Staff xem timesheet của chính mình. */
    List<Timesheet> findByStaff_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer staffId);

    /** TL duyệt: timesheet của thành viên trong team mình phụ trách. */
    List<Timesheet> findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer tlStaffId);

    /** PM duyệt: timesheet thuộc dự án mình sở hữu. */
    List<Timesheet> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByWorkDateDesc(Integer pmStaffId);

    /**
     * GBR: tối đa 1 bản ghi / staff / project / ngày.
     *
     * Chặn chấm công trùng khi tạo bản ghi mới. Bản ghi đã xoá mềm cố ý không tính,
     * nhờ vậy nhân sự xoá nhầm vẫn chấm lại được đúng ngày đó. Cùng một người trong
     * cùng một ngày vẫn được chấm cho nhiều dự án khác nhau.
     */
    boolean existsByStaff_StaffIdAndProject_ProjectIdAndWorkDateAndDeletedFalse(
            Integer staffId, Long projectId, LocalDate workDate);
}
