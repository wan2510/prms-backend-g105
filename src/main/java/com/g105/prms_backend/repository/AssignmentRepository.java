package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.Assignment;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Confirmed','Active') AND a.deleted = false")
    List<Assignment> findActiveByStaff(@Param("staffId") Integer staffId);

    @Query("SELECT COALESCE(SUM(a.allocationPercent), 0) FROM Assignment a "
            + "WHERE a.staff.staffId = :staffId AND a.status IN ('Confirmed','Active') AND a.deleted = false")
    java.math.BigDecimal sumAllocationByStaff(@Param("staffId") Integer staffId);

    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Proposed','Confirmed','Active') AND a.deleted = false")
    List<Assignment> findFutureActiveByStaff(@Param("staffId") Integer staffId);

    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId AND a.deleted = false "
            + "ORDER BY a.startDate DESC")
    List<Assignment> findAllByStaffOrderByStartDateDesc(@Param("staffId") Integer staffId);

    /** SCR-30: chỉ allocation đã sinh từ request PM duyệt mới là nguồn giao task. */
    @Query("SELECT a FROM Assignment a WHERE a.project.projectId = :projectId "
            + "AND a.deleted = false AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE') ORDER BY a.staff.fullName")
    List<Assignment> findTaskAssignableByProject(@Param("projectId") Long projectId);

    @Query("SELECT COUNT(a) > 0 FROM Assignment a WHERE a.project.projectId = :projectId "
            + "AND a.staff.staffId = :staffId AND a.deleted = false "
            + "AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE')")
    boolean existsTaskAssignableByProjectAndStaff(@Param("projectId") Long projectId,
                                                  @Param("staffId") Integer staffId);
}
