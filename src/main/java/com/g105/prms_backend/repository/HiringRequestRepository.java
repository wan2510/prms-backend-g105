package com.g105.prms_backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.g105.prms_backend.model.entity.HiringRequest;

@Repository
public interface HiringRequestRepository extends JpaRepository<HiringRequest, Long> {
    List<HiringRequest> findByStatusIgnoreCaseOrderByCreatedAtDesc(String status);
    List<HiringRequest> findAllByOrderByCreatedAtDesc();

    /** UC-51 BR-01: RM sees only the requests they submitted. */
    List<HiringRequest> findByRequestedByRm_StaffIdOrderByCreatedAtDesc(Integer staffId);

    /** UC-49 AF-02: duplicate-PENDING warning for the same RM + job position. */
    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(h) > 0 FROM HiringRequest h "
            + "WHERE h.requestedByRm.staffId = :rmStaffId "
            + "AND h.jobPosition.jobPositionId = :jobPositionId "
            + "AND UPPER(h.status) = 'PENDING'")
    boolean existsPendingForRmAndPosition(
            @org.springframework.data.repository.query.Param("rmStaffId") Integer rmStaffId,
            @org.springframework.data.repository.query.Param("jobPositionId") Integer jobPositionId);

    /**
     * HR dashboard: số yêu cầu đã được Director duyệt và đang chờ HR xử lý.
     * Chỉ đếm 'APPROVED' — 'INPROGRESS' đã bị bỏ vì không nằm trong CHECK
     * constraint chk_hrq_status nên không bao giờ tồn tại trong DB.
     */
    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(h) FROM HiringRequest h WHERE UPPER(h.status) = 'APPROVED'")
    long countAwaitingHrAction();
}
