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
 *
 * <p>Ý nghĩa nghiệp vụ: PM liệt kê rõ những hạng mục dự án CÓ làm và những
 * hạng mục KHÔNG làm, để tránh tranh cãi phạm vi với khách hàng về sau. Mỗi
 * {@link Task} có thể gắn tuỳ chọn vào một scope item của cùng dự án nhằm
 * chứng minh công việc đang làm nằm trong phạm vi đã thống nhất.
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

    /**
     * BF-03 / UC-30 — đồng bộ Azure DevOps: id work item bên Azure và trạng thái
     * sync (SYNCED | NOT_SYNCED | FAILED). Cột additive (nullable), Hibernate
     * ddl-auto=update tự thêm. Sync là bước tự động của System khi tạo scope.
     */
    @Column(name = "azure_work_item_id")
    private Long azureWorkItemId;

    @Column(name = "azure_sync_status", length = 20)
    private String azureSyncStatus;

    /**
     * Tên ngắn của hạng mục. Là cột NOT NULL nhưng UI không cho nhập riêng,
     * nên prePersist tự lấy 200 ký tự đầu của {@link #description}.
     */
    @Column(name = "scope_name", nullable = false, length = 200)
    private String scopeName;

    /**
     * Cột NOT NULL kế thừa từ schema, chỉ được gán một lần lúc tạo bản ghi
     * (IN_SCOPE / OUT_OF_SCOPE suy ra từ {@link #inScope}) và không có luồng
     * nghiệp vụ nào đọc hay cập nhật lại. Cờ {@link #inScope} mới là nguồn
     * thông tin thật sự.
     */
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
