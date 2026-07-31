package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.EvaluationSchedule;

/**
 * Truy vấn lịch đánh giá kỹ năng (evaluation schedule) — do HR mở sau khi duyệt
 * skill update request và giao cho một Team Lead chấm.
 * Vòng đời status: PENDING → ACCEPTED | DECLINED | CANCELLED, ACCEPTED → COMPLETED.
 */
public interface EvaluationScheduleRepository extends JpaRepository<EvaluationSchedule, Long> {

    /**
     * UC-15 BR-02: at most one PENDING schedule per staff member.
     *
     * Chặn HR mở lịch đánh giá thứ hai cho cùng một nhân sự khi lịch cũ chưa được
     * TL trả lời. Chỉ 'PENDING' mới bị coi là đang treo: lịch đã ACCEPTED,
     * DECLINED, CANCELLED hay COMPLETED đều không cản việc mở lịch mới.
     */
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
