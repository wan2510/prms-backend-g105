package com.g105.prms_backend.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.g105.prms_backend.model.entity.ResourcePlan;

@Repository
public interface ResourcePlanRepository extends JpaRepository<ResourcePlan, UUID> {
    List<ResourcePlan> findByStatusIgnoreCaseAndIsDeletedFalseOrderByCreatedAtDesc(String status);
    List<ResourcePlan> findByIsDeletedFalseOrderByCreatedAtDesc();
}