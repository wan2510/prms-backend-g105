package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "hiring_request")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HiringRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hiring_request_id")
    private Long hiringRequestId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by_rm_id", nullable = false)
    private StaffMember requestedByRm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_director_id")
    private StaffMember approvedByDirector;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id", nullable = false)
    private JobPosition jobPosition;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    // UC-49 BR-01: the request must reference at least one Skillset. Maps the
    // pre-existing `hiring_request_skill` table that was documented in the class
    // comment above as intentionally unmapped — now required by the UCS.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "hiring_request_skill", joinColumns = @JoinColumn(name = "hiring_request_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private java.util.Set<Skillset> requiredSkills = new java.util.HashSet<>();

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "reason", columnDefinition = "NVARCHAR(MAX)")
    private String reason;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "decision_reason", columnDefinition = "NVARCHAR(MAX)")
    private String decisionReason;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
