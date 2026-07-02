package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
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

@Entity @Table(name = "Assignment")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Assignment {
    @Id @Column(name = "assignment_id") UUID assignmentId;
    @Column(name = "allocation_percent") BigDecimal allocationPercent;
    @Column(name = "start_date") LocalDate startDate;
    @Column(name = "end_date")   LocalDate endDate;
    @Column(name = "status")     String status;
    @Column(name = "is_deleted") boolean deleted;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false)   StaffMember staff;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false) Project project;

    @PrePersist void prePersist() {
        if (assignmentId == null) assignmentId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
