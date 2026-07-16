package com.g105.prms_backend.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ResolutionProposal;

public interface ResolutionProposalRepository extends JpaRepository<ResolutionProposal, Long> {
    List<ResolutionProposal> findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(Long conflictCaseId);
    Optional<ResolutionProposal> findById(Long id);
}
