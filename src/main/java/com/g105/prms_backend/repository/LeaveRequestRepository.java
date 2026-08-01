package com.g105.prms_backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.LeaveRequest;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /** UC-07 BR-01: staff see only their own leave requests. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findByStaff(@Param("staffId") Integer staffId);

    /** RM/Director xem toàn trung tâm (read-only kể từ 2026-07, TL mới là người duyệt). */
    @Query("SELECT l FROM LeaveRequest l WHERE l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findAllActive();

    /**
     * Đơn của nhân viên thuộc team mà TL này phụ trách — TL là người duyệt.
     * Cùng cách xác định team với SkillUpdateRequestRepository.findByTeamLead.
     */
    @Query("SELECT l FROM LeaveRequest l WHERE l.staff.team.teamLead.staffId = :tlStaffId "
            + "AND l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findByTeamLead(@Param("tlStaffId") Integer tlStaffId);

    /**
     * Overlap guard: đơn đang chờ hoặc ĐÃ DUYỆT phủ cùng khoảng thời gian.
     * Lưu ý: DB chk_leave_status dùng 'ACCEPTED' (không phải 'APPROVED') — trước đây
     * query dò 'APPROVED' nên không bao giờ khớp đơn đã duyệt, khiến chốt trùng lịch
     * mất tác dụng với chính các đơn đã được duyệt.
     */
    @Query("SELECT COUNT(l) > 0 FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.status IN ('PENDING','ACCEPTED') AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlapping(@Param("staffId") Integer staffId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate);

    /** Như existsOverlapping nhưng bỏ qua chính đơn đang sửa (dùng cho update). */
    @Query("SELECT COUNT(l) > 0 FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.leaveRequestId <> :excludeId "
            + "AND l.status IN ('PENDING','ACCEPTED') AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlappingExcluding(@Param("staffId") Integer staffId,
                                       @Param("excludeId") Long excludeId,
                                       @Param("startDate") LocalDate startDate,
                                       @Param("endDate") LocalDate endDate);

    /** Approved-leave markers in a period (workload/dashboard views, UC-23/UC-39). */
    @Query("SELECT l FROM LeaveRequest l WHERE l.status = 'ACCEPTED' AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<LeaveRequest> findApprovedInPeriod(@Param("startDate") LocalDate startDate,
                                            @Param("endDate") LocalDate endDate);
}
