package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "ResolutionProposal")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ResolutionProposal {
    @Id @Column(name = "proposal_id") UUID proposalId;
    // option_type: Reassign|SplitAllocation|DeferProject|HireExternal|AcceptRisk|Other
    @Column(name = "option_type")      String optionType;
    @Column(name = "description",      columnDefinition = "NVARCHAR(MAX)") String description;
    @Column(name = "response_status")  String responseStatus; // Pending|Accepted|Rejected|Superseded
    @Column(name = "responded_at")     OffsetDateTime respondedAt;
    @Column(name = "responded_by")     UUID respondedBy;
    @Column(name = "created_at")       OffsetDateTime createdAt;
    @Column(name = "updated_at")       OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false) ConflictCase conflictCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by", nullable = false) StaffMember proposedBy;

    @PrePersist void prePersist() {
        if (proposalId == null) proposalId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
