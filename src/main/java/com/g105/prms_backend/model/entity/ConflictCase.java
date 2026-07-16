package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "conflict_case")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ConflictCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "conflict_case_id")
    private Long conflictCaseId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    @Column(name = "conflict_type", nullable = false, length = 30)
    private String conflictType;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)")
    private String description;

    @Column(name = "rm_analysis", columnDefinition = "NVARCHAR(MAX)")
    private String rmAnalysis;

    @Column(name = "detected_at", nullable = false)
    private OffsetDateTime detectedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        detectedAt = createdAt = updatedAt = OffsetDateTime.now();
    }
}
