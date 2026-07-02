package com.g105.prms_backend.model.entity;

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

@Entity @Table(name = "Project")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Project {
    @Id @Column(name = "project_id") UUID projectId;
    @Column(name = "project_name", nullable = false) String projectName;
    @Column(name = "azure_devops_project_id") String azureDevopsProjectId;
    @Column(name = "status") String status;
    @Column(name = "is_deleted") boolean deleted;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_pm_id", nullable = false) StaffMember ownerPm;

    @PrePersist void prePersist() {
        if (projectId == null) projectId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
