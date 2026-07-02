package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "ConflictCase")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ConflictCase {
    @Id @Column(name = "conflict_case_id") UUID conflictCaseId;
    @Column(name = "conflict_type") String conflictType;  // OverAllocation|ScheduleOverlap|SkillMismatch|LeaveConflict|Other
    @Column(name = "detected_at")   OffsetDateTime detectedAt;
    @Column(name = "status")        String status;         // Open|InReview|Resolved|Escalated|Closed
    @Column(name = "description",   columnDefinition = "NVARCHAR(MAX)") String description;
    @Column(name = "created_at")    OffsetDateTime createdAt;
    @Column(name = "updated_at")    OffsetDateTime updatedAt;
    @Column(name = "created_by")    UUID createdBy;
    @Column(name = "updated_by")    UUID updatedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false) StaffMember staff;

    @PrePersist void prePersist() {
        if (conflictCaseId == null) conflictCaseId = UUID.randomUUID();
        detectedAt = createdAt = updatedAt = OffsetDateTime.now();
    }
}
