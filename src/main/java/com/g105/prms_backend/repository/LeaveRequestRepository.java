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

    /** UC-07 BR-01: RM sees leave requests for all staff. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findAllActive();

    /** Overlap guard: an already APPROVED or PENDING request covering the same period. */
    @Query("SELECT COUNT(l) > 0 FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.status IN ('PENDING','APPROVED') AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlapping(@Param("staffId") Integer staffId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate);

    /** Approved-leave markers in a period (workload/dashboard views, UC-23/UC-39). */
    @Query("SELECT l FROM LeaveRequest l WHERE l.status = 'APPROVED' AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<LeaveRequest> findApprovedInPeriod(@Param("startDate") LocalDate startDate,
                                            @Param("endDate") LocalDate endDate);
}
