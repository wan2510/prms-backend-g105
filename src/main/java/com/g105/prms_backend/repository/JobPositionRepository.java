package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.JobPosition;

import java.util.List;
import java.util.UUID;
public interface JobPositionRepository extends JpaRepository<JobPosition, UUID> {
    List<JobPosition> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
