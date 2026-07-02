package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ResourcePlan")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourcePlan {

    @Id
    @Column(name = "resource_plan_id")
    private UUID resourcePlanId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "title")
    private String title;

    @Column(name = "quantity")
    private short quantity; 

    @Column(name = "priority", length = 20)
    private String priority; 

    @Column(name = "planned_start_date")
    private LocalDate plannedStartDate;

    @Column(name = "planned_end_date")
    private LocalDate plannedEndDate;

    @Column(name = "justification", columnDefinition = "NVARCHAR(MAX)")
    private String justification;

    @Column(name = "status", length = 20)
    private String status; 

    @Column(name = "is_deleted")
    private boolean isDeleted;

    @Column(name = "created_at")
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "ResourcePlan_Skillset",
        joinColumns = @JoinColumn(name = "resource_plan_id")
    )
    @Builder.Default
    private List<ResourcePlanSkillSet> skills = new ArrayList<>();

    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResourcePlanSkillSet {
        @Column(name = "skillset_id", nullable = false)
        private UUID skillsetId;

        // FIX CHÍNH XÁC TẠI ĐÂY: Đổi từ Integer sang Short để khớp hoàn toàn với SMALLINT trong SQL Server
        @Column(name = "min_proficiency")
        private Short minProficiency; 

        @Column(name = "is_mandatory")
        private boolean isMandatory;
    }
}