package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

/**
 * Replaces the old "ResolutionProposal" entity (which had no matching table).
 * Maps 1:1 to table `vote` in PRMS_Database.sql.
 *
 * DB-SYNC NOTE / business mapping:
 *   - old ResolutionProposal.optionType (free-text option) -> resolveWay (FK to dictionary `resolve_way`)
 *   - old ResolutionProposal.proposedBy  -> voterStaff (the staff proposing/casting this vote)
 *   - old ResolutionProposal.description -> comment
 *   - old ResolutionProposal.responseStatus (Pending/Accepted/Rejected/Superseded)
 *         -> decision (AGREE/DISAGREE/ABSTAIN), per DB CHECK constraint chk_vote_decision.
 *     The first vote a staff casts for a conflict IS the "proposal" (decision=AGREE);
 *     other stakeholders "respond" by casting their own vote (AGREE/DISAGREE/ABSTAIN)
 *     for the same conflict. uq_vote_conflict_voter enforces one vote per (conflict, voter).
 *   - old ResolutionProposal.respondedAt/respondedBy -> voted_at / voterStaff (a vote is
 *     a single atomic act, there is no separate "response" record in this schema).
 */
@Entity @Table(name = "vote")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Vote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_id")
    private Long voteId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false)
    private ConflictCase conflictCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolve_way_id", nullable = false)
    private ResolveWay resolveWay;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_staff_id", nullable = false)
    private StaffMember voterStaff;

    @Column(name = "decision", nullable = false, length = 30)
    private String decision;

    @Column(name = "comment", columnDefinition = "NVARCHAR(MAX)")
    private String comment;

    @Column(name = "voted_at", nullable = false)
    private OffsetDateTime votedAt;

    @PrePersist
    void prePersist() {
        votedAt = OffsetDateTime.now();
    }
}
