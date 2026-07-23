package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

/**
 * BF-07/BF-09 "Periodic Resource Reporting" — TL/PM nộp báo cáo tiến độ lên
 * trên, RM duyệt/từ chối, các role còn lại (HR, Director) chỉ xem (SCR-24).
 *
 * Bảng này KHÔNG có trong PRMS_DB gốc (chỉ có report_type là dictionary) —
 * đây là bổ sung additive, không đụng tới bảng/entity nào khác.
 * spring.jpa.hibernate.ddl-auto=update nên Hibernate tự tạo bảng khi chạy;
 * script SQL tương ứng có trong db/migration để dùng khi cần chạy tay.
 */
@Entity
@Table(name = "report")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Report {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long reportId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_type_id", nullable = false)
    private ReportType reportType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_staff_id", nullable = false)
    private StaffMember senderStaff;

    @Column(name = "content", columnDefinition = "NVARCHAR(MAX)")
    private String summary;

    // PENDING | REVIEWED | REJECTED
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id")
    private StaffMember reviewedBy;

    @Column(name = "review_note", columnDefinition = "NVARCHAR(MAX)")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "title", nullable = false, length = 250)
    private String title;

    @Column(name = "department_id")
    private Integer departmentId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (title == null)
            title = "(no title)";
        if (status == null)
            status = "DRAFT";
    }
}
