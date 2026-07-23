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
 * SCR-29 / UC-22 — Scope item (deliverable/boundary) của một Project.
 *
 * Bảng `project_scope` KHÔNG có trong PRMS_DB gốc — bổ sung additive;
 * Hibernate ddl-auto=update tự tạo. Script DDL tay có trong db/migration.
 *
 * BR-01 (UC-22): mỗi scope item bắt buộc đánh dấu In-Scope hay Out-of-Scope
 * (cột `in_scope` NOT NULL).
 */
@Entity
@Table(name = "project_scope")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectScope {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "scope_id")
    private Long scopeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    /** true = In-Scope, false = Out-of-Scope. */
    @Column(name = "in_scope", nullable = false)
    private boolean inScope;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "deleted", nullable = false, columnDefinition = "bit not null default 0")
    private boolean deleted;

    @Column(name = "scope_name", nullable = false, length = 200)
    private String scopeName;

    @Column(name = "status", nullable = false, length = 30)
    private String scopeStatus;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (scopeName == null) scopeName = (description != null && description.length() > 0) ? (description.length() > 200 ? description.substring(0, 200) : description) : "Scope";
        if (scopeStatus == null) scopeStatus = inScope ? "IN_SCOPE" : "OUT_OF_SCOPE";
    }
}
