package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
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
 * UC-07 (View List Leave Request), UC-08 (Change Status of Leave Request, RM),
 * UC-09 (Create Leave Request, Staff) — SCR-03/08, TDS entity "LeaveRecord".
 *
 * Lifecycle: PENDING → APPROVED | REJECTED (RM decision, UC-08)
 *            PENDING → CANCELLED (requesting staff, SCR-03).
 *
 * Approved leave is surfaced as a LeaveMarker on workload/dashboard views
 * (UC-08 step: system records the period as a marker; consumed by UC-23/UC-39).
 */
@Entity
@Table(name = "leave_request")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "leave_request_id")
    private Long leaveRequestId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    /** Annual | Sick | Unpaid | Maternity | Paternity | Compassionate | Other (TDS). */
    @Column(name = "leave_type", length = 30)
    private String type;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Must be >= startDate (TDS CHECK, validated in service). */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "status", length = 30, nullable = false)
    private String status;

    /** RM decision detail — rejection reason is required by SCR-08. */
    @Column(name = "reject_reason", length = 300)
    private String decisionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private StaffMember decidedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime decidedAt;

    @Column(name = "deleted", nullable = false, columnDefinition = "bit not null default 0")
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
