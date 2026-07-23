package com.g105.prms_backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.StaffMember;

public interface StaffMemberRepository extends JpaRepository<StaffMember, Integer> {

    @Query("SELECT s FROM StaffMember s LEFT JOIN FETCH s.team WHERE s.deleted = false")
    List<StaffMember> findAllActiveWithTeam();

    List<StaffMember> findByDeletedFalse();

    /** UC-01 BR-01: Employee Code unique across all StaffMember records. */
    Optional<StaffMember> findByEmployeeCodeIgnoreCaseAndDeletedFalse(String employeeCode);

    /**
     * UC-06 — staff directory with optional filters (job level, job position,
     * skillset, status) and name search, paginated and sorted via Pageable.
     */
    @Query("SELECT DISTINCT s FROM StaffMember s LEFT JOIN s.skills sk "
            + "WHERE s.deleted = false "
            + "AND (:jobLevelId IS NULL OR s.jobLevel.jobLevelId = :jobLevelId) "
            + "AND (:jobPositionId IS NULL OR s.jobPosition.jobPositionId = :jobPositionId) "
            + "AND (:skillsetId IS NULL OR sk.skillsetId = :skillsetId) "
            + "AND (:status IS NULL OR UPPER(s.status) = UPPER(:status)) "
            + "AND (:search IS NULL OR LOWER(s.fullName) LIKE LOWER(CONCAT('%', :search, '%')) "
            + "     OR LOWER(s.employeeCode) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<StaffMember> search(@Param("jobLevelId") Integer jobLevelId,
                             @Param("jobPositionId") Integer jobPositionId,
                             @Param("skillsetId") Integer skillsetId,
                             @Param("status") String status,
                             @Param("search") String search,
                             Pageable pageable);

    @Query("SELECT COUNT(s) FROM StaffMember s WHERE s.deleted = false")
    long countActiveRecords();

    @Query("SELECT COUNT(s) FROM StaffMember s WHERE s.deleted = false "
            + "AND UPPER(s.status) = UPPER(:status)")
    long countByStatusValue(@Param("status") String status);

    @Query("SELECT s.status, COUNT(s) FROM StaffMember s WHERE s.deleted = false GROUP BY s.status")
    List<Object[]> countGroupByStatus();

    @Query("SELECT COUNT(s) FROM StaffMember s WHERE s.deleted = false "
            + "AND s.createdAt >= :from")
    long countCreatedSince(@Param("from") java.time.OffsetDateTime from);

    /** TL dashboard: số thành viên thuộc team mà nhân sự này làm Team Lead. */
    @Query("SELECT COUNT(s) FROM StaffMember s WHERE s.deleted = false "
            + "AND s.team.teamLead.staffId = :tlStaffId")
    long countByTeamLead(@Param("tlStaffId") Integer tlStaffId);

    /** TL team management: danh sách thành viên thuộc team TL phụ trách. */
    @Query("SELECT s FROM StaffMember s WHERE s.deleted = false "
            + "AND s.team.teamLead.staffId = :tlStaffId ORDER BY s.fullName")
    List<StaffMember> findTeamMembersByTeamLead(@Param("tlStaffId") Integer tlStaffId);
}
