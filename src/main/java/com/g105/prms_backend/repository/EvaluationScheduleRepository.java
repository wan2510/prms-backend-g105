package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.EvaluationSchedule;

public interface EvaluationScheduleRepository extends JpaRepository<EvaluationSchedule, Long> {

    /** UC-15 BR-02: at most one PENDING schedule per staff member. */
    @Query("SELECT COUNT(s) > 0 FROM EvaluationSchedule s "
            + "WHERE s.staff.staffId = :staffId AND s.status = 'PENDING' AND s.deleted = false")
    boolean existsPendingForStaff(@Param("staffId") Integer staffId);

    @Query("SELECT s FROM EvaluationSchedule s WHERE s.staff.staffId = :staffId "
            + "AND s.deleted = false ORDER BY s.createdAt DESC")
    List<EvaluationSchedule> findByStaff(@Param("staffId") Integer staffId);

    @Query("SELECT s FROM EvaluationSchedule s WHERE s.teamLead.staffId = :tlStaffId "
            + "AND s.deleted = false ORDER BY s.createdAt DESC")
    List<EvaluationSchedule> findByTeamLead(@Param("tlStaffId") Integer tlStaffId);
}
