package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

/**
 * Replaces the old "ResourcePlan" entity, which had no matching table in
 * PRMS_Database.sql (no `resource_plan` / `ResourcePlan_Skillset` table exists).
 * The closest structural match for a "request to add headcount with required
 * skills, reviewed by Director" is table `hiring_request` (+ `hiring_request_skill`,
 * not mapped here as a full relation to keep scope minimal - see note below).
 *
 * DB-SYNC / business mapping (lossy, documented):
 *   - title            -> no equivalent column; folded into `reason`
 *   - quantity          -> quantity (DB: INT, was SMALLINT on old entity)
 *   - priority          -> no equivalent column; folded into `reason`
 *   - plannedStartDate/plannedEndDate -> no equivalent column; folded into `reason`
 *   - justification     -> reason
 *   - status "DRAFT"/"SUBMITTED" -> DB CHECK only allows
 *     PENDING/APPROVED/REJECTED/CANCELLED/FULFILLED. DRAFT and SUBMITTED are both
 *     represented as PENDING (see ResourceRequestService for the simplified
 *     workflow this implies).
 *   - project link      -> NOT present on hiring_request (no project_id column);
 *     removed. This is a real business-scope reduction versus the old entity and
 *     should be confirmed with the team.
 *   - skills list        -> NOW mapped as ManyToMany over `hiring_request_skill`
 *     (UC-49 BR-01 requires >=1 skillset per hiring request).
 */
@Entity @Table(name = "hiring_request")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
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
    @JoinTable(name = "hiring_request_skill",
            joinColumns = @JoinColumn(name = "hiring_request_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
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
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
