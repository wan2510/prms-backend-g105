package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.AllocationRequest;

public interface AllocationRequestRepository extends JpaRepository<AllocationRequest, Long> {

    /** PM xem yêu cầu do mình tạo (SCR-47). */
    List<AllocationRequest> findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);

    /** Danh sách theo trạng thái (TL xem các yêu cầu đang mở). */
    List<AllocationRequest> findByStatusIgnoreCaseAndDeletedFalseOrderByCreatedAtDesc(String status);

    List<AllocationRequest> findByDeletedFalseOrderByCreatedAtDesc();

    /**
     * Tất cả yêu cầu của 1 dự án — dùng để chặn TL gửi trùng 1 nhân sự
     * cho 2 yêu cầu khác nhau của cùng dự án (SCR-48).
     */
    List<AllocationRequest> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(Long projectId);

    /** Đếm yêu cầu theo trạng thái — phục vụ badge/dashboard (SCR-23). */
    long countByStatusIgnoreCaseAndDeletedFalse(String status);
}
