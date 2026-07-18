package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * BF-03 / FT-23 — Task nội bộ PRMS (nguồn chuẩn), có liên kết tuỳ chọn tới một
 * Work Item trên Azure DevOps (mô hình hybrid). Bảng mới `task` sẽ được
 * ddl-auto=update tạo khi khởi động; đặt tên cột tường minh (snake_case) cho
 * khớp quy ước schema hiện có.
 */
@Entity
@Table(name = "task")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "task_id")
    private Long taskId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Staff được giao (tuỳ chọn). */
    @ManyToOne
    @JoinColumn(name = "assigned_staff_id")
    private StaffMember assignedStaff;

    // NVARCHAR để lưu Unicode (tiếng Việt); varchar mặc định của SQL Server làm
    // ký tự có dấu biến thành '?'.
    @Column(name = "title", nullable = false, columnDefinition = "NVARCHAR(300)")
    private String title;

    @Column(name = "description", columnDefinition = "NVARCHAR(2000)")
    private String description;

    /** TODO | DOING | DONE (PRMS). */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Id Work Item bên Azure DevOps nếu đã sync. */
    @Column(name = "azure_work_item_id")
    private Long azureWorkItemId;

    /** NOT_SYNCED | SYNCED | FAILED. */
    @Column(name = "azure_sync_status", length = 30)
    private String azureSyncStatus;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = OffsetDateTime.now();
        if (status == null) status = "TODO";
        if (azureSyncStatus == null) azureSyncStatus = "NOT_SYNCED";
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
