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
 * BF-07/BF-09 "Periodic Resource Reporting" — TL/PM nộp báo cáo tiến độ lên
 * trên, RM duyệt/từ chối, các role còn lại (HR, Director) chỉ xem (SCR-24).
 *
 * Bảng này KHÔNG có trong PRMS_DB gốc (chỉ có report_type là dictionary) —
 * đây là bổ sung additive, không đụng tới bảng/entity nào khác.
 * spring.jpa.hibernate.ddl-auto=update nên Hibernate tự tạo bảng khi chạy;
 * script SQL tương ứng có trong db/migration để dùng khi cần chạy tay.
 *
 * <p>Vòng đời thực tế theo ReportService: TL/PM nộp báo cáo → SENT; RM xem và
 * bấm duyệt → RECEIVED, hoặc bấm từ chối → ARCHIVED. Chỉ báo cáo đang ở SENT
 * mới sửa hoặc duyệt được.
 *
 * <p>LƯU Ý KHÔNG NHẤT QUÁN: prePersist đặt mặc định "DRAFT" — một giá trị
 * không nằm trong luồng trên và không service nào đọc tới; mọi báo cáo tạo qua
 * ReportService đều được gán thẳng SENT.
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

    /** Dự án được báo cáo; null với báo cáo cấp phòng ban không gắn dự án cụ thể. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    /** TL hoặc PM đứng tên nộp báo cáo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_staff_id", nullable = false)
    private Staff senderStaff;

    /** Nội dung báo cáo (cột DB tên là content, field đặt tên summary). */
    @Column(name = "content", columnDefinition = "NVARCHAR(MAX)")
    private String summary;

    // SENT (đã nộp, chờ RM) | RECEIVED (RM đã duyệt) | ARCHIVED (RM từ chối, xếp lại)
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** RM đã xử lý báo cáo; null khi báo cáo còn chờ duyệt. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id")
    private Staff reviewedBy;

    /** Nhận xét của RM, đặc biệt là lý do từ chối để người nộp sửa và gửi lại. */
    @Column(name = "review_note", columnDefinition = "NVARCHAR(MAX)")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "title", nullable = false, length = 250)
    private String title;

    /**
     * Phòng ban (bảng `department`, tức entity {@link Department}) của báo cáo, lưu
     * dạng số nguyên thô chứ không phải quan hệ; dùng khi báo cáo thuộc về một
     * team thay vì một dự án.
     */
    @Column(name = "department_id")
    private Integer departmentId;

    // ── Luồng báo cáo DOCX mới (BF-07/BF-09, additive) ──────────────────
    /** Role NHẬN báo cáo do người gửi chọn (vd RESOURCE_MANAGER, DIRECTOR).
     *  Quyết định loại báo cáo/template; Director vẫn là cấp duyệt cuối. */
    @Column(name = "recipient_role", length = 30)
    private String recipientRole;

    /** Kỳ báo cáo (vd "2026-08"), nhập khi gửi. */
    @Column(name = "report_period", length = 50)
    private String reportPeriod;

    /** Đường dẫn file .docx đã nộp (lưu trên đĩa server, DB chỉ giữ path). */
    @Column(name = "file_path", length = 500)
    private String filePath;

    /** Đường dẫn file .pdf preview (null nếu môi trường không convert được). */
    @Column(name = "preview_path", length = 500)
    private String previewPath;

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
