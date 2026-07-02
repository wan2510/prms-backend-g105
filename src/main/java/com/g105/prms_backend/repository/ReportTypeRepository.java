package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ReportType;

import java.util.List;
import java.util.UUID;
public interface ReportTypeRepository extends JpaRepository<ReportType, UUID> {
    List<ReportType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    long countByActiveTrue();
}
