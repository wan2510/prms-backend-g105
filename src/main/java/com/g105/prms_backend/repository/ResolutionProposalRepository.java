package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ResolutionProposal;

import java.util.List;
import java.util.UUID;
public interface ResolutionProposalRepository extends JpaRepository<ResolutionProposal, UUID> {
    List<ResolutionProposal> findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(UUID caseId);
    List<ResolutionProposal> findByConflictCase_ConflictCaseIdAndResponseStatus(UUID caseId, String status);
}
