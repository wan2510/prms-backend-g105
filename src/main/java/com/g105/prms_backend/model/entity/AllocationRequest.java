package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-47/48/49 — Yêu cầu nguồn lực (Allocation Request). Map bảng
 * `allocation_request` (chk_ar_status). PM tạo yêu cầu (SUBMITTED) → TL trong
 * team đề xuất ứng viên & confirm (ALLOCATED, sinh 1 dòng allocation) hoặc raise
 * conflict (CONFLICTED). Là entity mới, không đụng entity Assignment sẵn có.
 */
@Entity
@Table(name = "allocation_request")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "allocation_request_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Task cụ thể cần người (tuỳ chọn). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by_pm_id", nullable = false)
    private StaffMember requestedByPm;

    /** Ứng viên do TL đề xuất. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_staff_id")
    private StaffMember requestedStaff;

    /** TL đã xử lý yêu cầu. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_tl_id")
    private StaffMember reviewedByTl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id")
    private JobPosition jobPosition;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    /** Kỹ năng yêu cầu (tuỳ chọn). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "allocation_request_skill",
            joinColumns = @JoinColumn(name = "allocation_request_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private Set<Skillset> requiredSkills = new HashSet<>();

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "effort_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal effortPercent;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** chk_ar_status: PENDING|SUBMITTED|REVIEWED|ALLOCATED|CONFLICTED|CANCELLED|FULFILLED */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "request_note", columnDefinition = "NVARCHAR(MAX)")
    private String requestNote;

    @Column(name = "review_note", columnDefinition = "NVARCHAR(MAX)")
    private String reviewNote;

    /** Trỏ tới conflict nếu TL raise (lưu id đơn giản, tránh phụ thuộc entity conflict). */
    @Column(name = "conflict_id")
    private Long conflictId;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = OffsetDateTime.now();
        if (status == null) status = "SUBMITTED";
        if (quantity == null) quantity = 1;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
