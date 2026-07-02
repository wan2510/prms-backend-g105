package com.g105.prms_backend.repository;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.ConflictCase;

public interface ConflictCaseRepository extends JpaRepository<ConflictCase, UUID> {
    List<ConflictCase> findByStatusOrderByDetectedAtDesc(String status);
    List<ConflictCase> findAllByOrderByDetectedAtDesc();

    @Query("SELECT DISTINCT c FROM ConflictCase c " +
           "JOIN Assignment a ON a.staff.staffId = c.staff.staffId " +
           "WHERE a.project.ownerPm.staffId = :pmStaffId AND a.deleted = false")
    List<ConflictCase> findByPmStaffId(@Param("pmStaffId") UUID pmStaffId);

    @Query("SELECT c FROM ConflictCase c WHERE c.staff.team.teamLead.staffId = :tlStaffId")
    List<ConflictCase> findByTeamLeadStaffId(@Param("tlStaffId") UUID tlStaffId);
}