package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.EscalationCase;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface EscalationCaseRepository extends JpaRepository<EscalationCase, UUID> {
    Optional<EscalationCase> findByConflictCase_ConflictCaseId(UUID conflictCaseId);
    List<EscalationCase> findAllByOrderByCreatedAtDesc();
}
