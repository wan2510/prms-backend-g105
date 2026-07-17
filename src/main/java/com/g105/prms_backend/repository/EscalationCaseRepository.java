package com.g105.prms_backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.EscalationCase;

public interface EscalationCaseRepository extends JpaRepository<EscalationCase, Long> {
    List<EscalationCase> findByStatusOrderByCreatedAtDesc(String status);
    List<EscalationCase> findAllByOrderByCreatedAtDesc();
    List<EscalationCase> findByConflictCase_ConflictCaseId(Long conflictCaseId);
}
