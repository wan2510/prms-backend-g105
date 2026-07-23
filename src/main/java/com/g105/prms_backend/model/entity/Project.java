package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "project")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Project {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "project_name", nullable = false, length = 250)
    private String projectName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_pm_id", nullable = false)
    private StaffMember ownerPm;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "azure_project_key", length = 200)
    private String azureDevopsProjectId;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "project_code", nullable = false, length = 50)
    private String projectCode;

    @Column(name = "project_type_id", nullable = false)
    private Integer projectTypeId;

    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)")
    private String description;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (projectCode == null)
            projectCode = "PRJ-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        if (projectTypeId == null)
            projectTypeId = 1;
    }
}
