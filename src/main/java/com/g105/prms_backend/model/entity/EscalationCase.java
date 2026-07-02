package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "EscalationCase")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EscalationCase {
    @Id @Column(name = "escalation_case_id") UUID escalationCaseId;
    @Column(name = "recommended_option",  columnDefinition = "NVARCHAR(MAX)") String recommendedOption;
    @Column(name = "director_decision",   columnDefinition = "NVARCHAR(MAX)") String directorDecision;
    @Column(name = "decision_rationale",  columnDefinition = "NVARCHAR(MAX)") String decisionRationale;
    @Column(name = "decision_at")         OffsetDateTime decisionAt;
    @Column(name = "created_at")          OffsetDateTime createdAt;
    @Column(name = "updated_at")          OffsetDateTime updatedAt;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false, unique = true) ConflictCase conflictCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_rm_id", nullable = false) StaffMember createdByRm;

    @PrePersist void prePersist() {
        if (escalationCaseId == null) escalationCaseId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
