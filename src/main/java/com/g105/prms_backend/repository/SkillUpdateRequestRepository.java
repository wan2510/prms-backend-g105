package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.SkillUpdateRequest;

public interface SkillUpdateRequestRepository extends JpaRepository<SkillUpdateRequest, Long> {

    /** UC-05 BR-01: at most one open request per staff+skill. */
    @Query("SELECT COUNT(r) > 0 FROM SkillUpdateRequest r "
            + "WHERE r.staff.staffId = :staffId AND r.skillset.skillsetId = :skillsetId "
            + "AND r.status IN ('PENDING','SCHEDULED','REVIEWED') AND r.deleted = false")
    boolean existsOpenForStaffAndSkill(@Param("staffId") Integer staffId,
                                       @Param("skillsetId") Integer skillsetId);

    /** UC-52 BR-01: HR sees all requests, most recent first. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findAllActive();

    /** SCR-13: Staff sees only their own requests. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.staff.staffId = :staffId "
            + "AND r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findByStaff(@Param("staffId") Integer staffId);

    /** SCR-13: TL sees only requests from members of the team they lead. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.staff.team.teamLead.staffId = :tlStaffId "
            + "AND r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findByTeamLead(@Param("tlStaffId") Integer tlStaffId);

    /** HR dashboard widget: open skill-request count (UC-39). */
    @Query("SELECT COUNT(r) FROM SkillUpdateRequest r "
            + "WHERE r.status IN ('PENDING','SCHEDULED','REVIEWED') AND r.deleted = false")
    long countOpen();
}
