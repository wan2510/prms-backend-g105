package com.g105.prms_backend.repository;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Vote;

import java.util.List;
import java.util.Optional;
public interface VoteRepository extends JpaRepository<Vote, Long> {
    List<Vote> findByConflictCase_ConflictCaseIdOrderByVotedAtAsc(Long conflictCaseId);
    Optional<Vote> findByConflictCase_ConflictCaseIdAndVoterStaff_StaffId(Long conflictCaseId, Integer voterStaffId);
}
