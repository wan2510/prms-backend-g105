package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Vote;

import java.util.List;
import java.util.Optional;
public interface VoteRepository extends JpaRepository<Vote, Long> {
    List<Vote> findByConflictCase_ConflictCaseIdOrderByVotedAtAsc(Long conflictCaseId);
    Optional<Vote> findByConflictCase_ConflictCaseIdAndVoterStaff_StaffId(Long conflictCaseId, Integer voterStaffId);

    // SCR-36 — vote gắn theo proposal (tally + chặn vote 2 lần trên cùng proposal)
    List<Vote> findByProposal_ProposalId(Long proposalId);
    Optional<Vote> findByProposal_ProposalIdAndVoterStaff_StaffId(Long proposalId, Integer voterStaffId);
}
