package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-15 (Send Evaluation Schedule, TL), UC-42 (Accept Schedule Evaluation
 * Request, Staff), UC-17 (Send Skill Evaluation Result) — SCR-14.
 *
 * Lifecycle: PENDING → ACCEPTED | DECLINED (staff response, UC-42)
 *            PENDING → CANCELLED (TL withdraws, UC-42 AF-01)
 *            ACCEPTED → COMPLETED (result recorded, UC-17).
 */
@Entity
@Table(name = "evaluation_schedule")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvaluationSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_id")
    private Long scheduleId;

    /** Originating skill update request, when scheduled from one (UC-15 step 1). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "skill_request_id")
    private SkillUpdateRequest skillRequest;

    /** Staff member being evaluated. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    /** Teamlead who proposed the schedule (must lead the staff member's team). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_lead_id", nullable = false)
    private StaffMember teamLead;

    /** Proposed date/time — must be in the future at creation (UC-15 BR-01). */
    @Column(name = "proposed_time", nullable = false)
    private OffsetDateTime proposedTime;

    /** Evaluation scope / notes (UC-15 request fields, max 500). */
    @Column(name = "scope", length = 500, nullable = false)
    private String scope;

    @Column(name = "status", length = 30, nullable = false)
    private String status;

    /** Optional reason recorded when staff declines (UC-42 AF-02, max 300). */
    @Column(name = "decline_reason", length = 300)
    private String declineReason;

    @Column(name = "responded_at")
    private OffsetDateTime respondedAt;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = "PENDING";
        }
    }
}
