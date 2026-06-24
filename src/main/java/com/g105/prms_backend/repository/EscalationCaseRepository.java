package com.g105.prms_backend.repository;
import com.g105.prms_backend.entity.EscalationCase;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface EscalationCaseRepository extends JpaRepository<EscalationCase, UUID> {
    Optional<EscalationCase> findByConflictCase_ConflictCaseId(UUID conflictCaseId);
    List<EscalationCase> findAllByOrderByCreatedAtDesc();
}
