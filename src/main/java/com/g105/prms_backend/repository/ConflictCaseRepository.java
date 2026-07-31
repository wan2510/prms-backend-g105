package com.g105.prms_backend.repository;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.ConflictCase;

/**
 * Truy vấn conflict case — hồ sơ xung đột nguồn lực sinh ra khi 1 nhân sự bị
 * phân bổ vượt ngưỡng công suất. RM nhìn toàn bộ, còn PM và TL chỉ nhìn phần
 * liên quan đến mình, nên hai query bên dưới định nghĩa hai lát cắt đó.
 * Trạng thái nghiệp vụ: RAISING, ANALYSING, Escalated, CLOSED/Closed.
 */
public interface ConflictCaseRepository extends JpaRepository<ConflictCase, Long> {
    List<ConflictCase> findByStatusOrderByDetectedAtDesc(String status);
    List<ConflictCase> findAllByOrderByDetectedAtDesc();

    /**
     * Các conflict case mà một PM có quyền thấy: xung đột của bất kỳ nhân sự nào
     * đang có phân bổ trong một dự án do PM này sở hữu — kể cả khi xung đột phát
     * sinh từ dự án khác, vì nó vẫn ăn vào công suất người của PM.
     *
     * DISTINCT là bắt buộc: một nhân sự có nhiều allocation trong các dự án của
     * cùng PM sẽ làm phép JOIN nhân bản cùng một conflict case.
     * Lưu ý: query không lọc theo trạng thái, bên gọi tự lọc case còn mở.
     */
    @Query("SELECT DISTINCT c FROM ConflictCase c "
           + "JOIN Assignment a ON a.staff.staffId = c.staff.staffId "
           + "WHERE a.project.ownerPm.staffId = :pmStaffId AND a.deleted = false")
    List<ConflictCase> findByPmStaffId(@Param("pmStaffId") Integer pmStaffId);

    /**
     * Các conflict case của nhân sự thuộc team mà người này làm Team Lead.
     * Phạm vi ở đây bám theo team (quan hệ quản lý), không bám theo dự án như bản của PM.
     */
    @Query("SELECT c FROM ConflictCase c WHERE c.staff.team.teamLead.staffId = :tlStaffId")
    List<ConflictCase> findByTeamLeadStaffId(@Param("tlStaffId") Integer tlStaffId);
}
