package com.g105.prms_backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.g105.prms_backend.model.entity.HiringRequest;

@Repository
public interface HiringRequestRepository extends JpaRepository<HiringRequest, Long> {
    List<HiringRequest> findByStatusIgnoreCaseOrderByCreatedAtDesc(String status);
    List<HiringRequest> findAllByOrderByCreatedAtDesc();
}
