package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "escalation_case")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EscalationCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "escalation_case_id")
    private Long escalationCaseId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false)
    private ConflictCase conflictCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_rm_id")
    private StaffMember createdByRm;

    @Column(name = "recommended_option", length = 100)
    private String recommendedOption;

    @Column(name = "final_analysis", columnDefinition = "NVARCHAR(MAX)")
    private String finalAnalysis;

    @Column(name = "director_decision", columnDefinition = "NVARCHAR(MAX)")
    private String directorDecision;

    @Column(name = "decision_rationale", columnDefinition = "NVARCHAR(MAX)")
    private String decisionRationale;

    @Column(name = "decision_at")
    private OffsetDateTime decisionAt;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (status == null)
            status = "PENDING";
    }
}
