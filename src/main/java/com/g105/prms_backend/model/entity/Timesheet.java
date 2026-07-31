package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * BF-07 / FT-32..35, FT-46/47 — Timesheet: Staff ghi số giờ thực tế theo dự án
 * theo ngày; TL (theo team) hoặc PM (theo dự án) duyệt/từ chối.
 * Bảng mới `timesheet` do ddl-auto=update tạo khi khởi động.
 *
 * <p>Mỗi bản ghi là một dòng chấm công: một nhân viên, một dự án, một ngày,
 * một số giờ. Nhân viên tự tạo và bản ghi vào thẳng trạng thái SUBMITTED —
 * không có bước nháp. Chỉ dòng đang SUBMITTED mới được sửa hoặc duyệt; đã
 * APPROVED hay REJECTED thì coi như chốt.
 *
 * <p>Phân biệt với {@link Assignment}: allocation là cam kết kế hoạch (dự kiến
 * dành bao nhiêu phần trăm công suất), còn timesheet là số giờ thực tế đã bỏ
 * ra — đối chiếu hai bên cho biết kế hoạch có sát thực tế hay không.
 */
@Entity
@Table(name = "timesheet")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Timesheet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "timesheet_id")
    private Long timesheetId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    /** GBR: > 0 và <= 24 giờ. */
    @Column(name = "logged_hours", nullable = false, precision = 5, scale = 2)
    private BigDecimal loggedHours;

    @Column(name = "note", columnDefinition = "NVARCHAR(500)")
    private String note;

    /** SUBMITTED | APPROVED | REJECTED. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Lý do TL/PM từ chối, hiển thị lại cho nhân viên để khai lại cho đúng. */
    @Column(name = "reject_reason", columnDefinition = "NVARCHAR(500)")
    private String rejectReason;

    /** TL của team hoặc PM của dự án đã duyệt/từ chối dòng chấm công này. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id")
    private StaffMember reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = "SUBMITTED";
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
