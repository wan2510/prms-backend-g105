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
 * SCR-29 / UC-21 — ProjectMilestone của một Project (Planning List, PM quản lý).
 *
 * Bảng `milestone` KHÔNG có trong PRMS_DB gốc — bổ sung additive;
 * Hibernate ddl-auto=update tự tạo. Script DDL tay có trong db/migration.
 *
 * BR-02 (UC-21): chỉ Create/Read/Update — KHÔNG xoá; milestone không dùng
 * nữa thì đặt status = CANCELLED (Task đã liên kết vẫn giữ tham chiếu).
 * (Cột `deleted` giữ theo convention chung của codebase nhưng không có
 * endpoint xoá.)
 *
 * <p>Ý nghĩa nghiệp vụ: milestone là mốc bàn giao của dự án ("xong giai đoạn
 * phân tích", "bàn giao bản beta"). PM tự tạo và cập nhật trong màn hình lập
 * kế hoạch. Mỗi {@link Task} có thể gắn tuỳ chọn vào một milestone để biết
 * công việc đó phục vụ mốc nào.
 *
 * <p>LƯU Ý: class tên ProjectMilestone nhưng bảng là `project_milestone`.
 */
@Entity
@Table(name = "project_milestone")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectMilestone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "milestone_id")
    private Long milestoneId;

    /** Dự án chứa mốc này; một dự án có nhiều milestone, milestone không dùng lại giữa các dự án. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "milestone_name", nullable = false, length = 150)
    private String name;

    /** Khoảng thời gian dự kiến của mốc; dùng để so với hạn của các task thuộc mốc. */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "description", length = 500)
    private String description;

    /** PENDING | IN_PROGRESS | COMPLETED | DELAYED | CANCELLED (khớp chk_milestone_status). */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "deleted", nullable = false, columnDefinition = "bit not null default 0")
    private boolean deleted;

    /**
     * BF-03 / UC-30 — đồng bộ Azure DevOps: id work item bên Azure và trạng thái
     * sync (SYNCED | NOT_SYNCED | FAILED). Cột additive (nullable), Hibernate
     * ddl-auto=update tự thêm. Sync là bước tự động của System khi tạo milestone.
     */
    @Column(name = "azure_work_item_id")
    private Long azureWorkItemId;

    @Column(name = "azure_sync_status", length = 20)
    private String azureSyncStatus;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (status == null) status = "PENDING";
    }
}
