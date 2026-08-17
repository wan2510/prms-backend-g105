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
 * Hồ sơ xung đột nguồn lực (conflict case) gắn với MỘT nhân viên. Map bảng
 * `conflict`.
 *
 * <p>Bản ghi hầu như luôn do hệ thống tự sinh chứ không do người dùng nhập:
 * ConflictService tạo ra khi phát hiện một nhân viên bị phân bổ vượt 100%
 * công suất, hoặc khi một đơn nghỉ phép được duyệt trùng với khoảng thời gian
 * người đó đang có phân bổ. Ngoài ra STAFF cũng có thể tự "giơ cờ" báo xung
 * đột, khi đó bản ghi được tạo với loại do người dùng chọn.
 *
 * <p>Vòng đời: DETECTED (vừa phát hiện) → ANALYSING (RM nhận phân tích) →
 * CLOSED (các bên thống nhất được phương án) hoặc RAISING (không thống nhất,
 * đã đẩy lên DIRECTOR qua {@link EscalationCase}).
 * LƯU Ý KHÔNG NHẤT QUÁN: EscalationService ghi trạng thái dạng PascalCase
 * ("Escalated", "Closed") trong khi ConflictService dùng chữ hoa, nên khi so
 * sánh status phải tính tới cả hai kiểu viết.
 *
 * <p>Xoay quanh mỗi conflict case là các {@link ResolutionProposal} (phương án
 * xử lý do RM/PM/TL đề xuất) và các {@link Vote} (phiếu bầu cho từng phương án).
 */
@Entity
@Table(name = "conflict")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Conflict {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "conflict_id")
    private Long conflictCaseId;

    /** Nhân viên bị ảnh hưởng — xung đột luôn quy về một người cụ thể. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "affected_staff_id", nullable = false)
    private Staff staff;

    /**
     * OVER_ALLOCATION | SCHEDULE_OVERLAP | SKILL_MISMATCH | LEAVE_CONFLICT |
     * OTHER. Giá trị ngoài danh sách này bị ConflictService quy về OTHER.
     */
    @Column(name = "conflict_type", nullable = false, length = 30)
    private String conflictType;

    /** DETECTED | ANALYSING | CLOSED | RAISING — xem vòng đời ở JavaDoc class. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Mô tả xung đột do hệ thống sinh (ví dụ tổng % vượt trần) hoặc do người báo nhập. */
    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)")
    private String description;

    /** Phần phân tích RM viết khi nhận case, là điều kiện để chuyển sang ANALYSING. */
    @Column(name = "rm_analysis", columnDefinition = "NVARCHAR(MAX)")
    private String rmAnalysis;

    /**
     * FINAL DECISION — loại phương án (Resolution Type) đã được CHỐT làm quyết định
     * cuối cùng. Cả hai con đường hội tụ về đây: (A) PM/RM/TL thống nhất một phương
     * án, hoặc (B) Director quyết định khi vụ việc được escalate. Khi khác null tức
     * đã chốt: chỉ hành động khớp với loại này mới được thực thi (khoá theo
     * {@code ResolutionPolicy}). null = chưa chốt, chưa khoá hành động.
     *
     * <p>Cột additive nullable — Hibernate ddl-auto=update tự thêm, không đổi schema tay.
     */
    @Column(name = "final_decision_type", length = 100)
    private String finalDecisionType;

    /** Nguồn của Final Decision: NORMAL (thống nhất thường) hoặc DIRECTOR (escalation). */
    @Column(name = "final_decision_source", length = 20)
    private String finalDecisionSource;

    /** Thời điểm chốt Final Decision. */
    @Column(name = "final_decision_at")
    private OffsetDateTime finalDecisionAt;

    /** Người chốt Final Decision (RM ở luồng thường, hoặc Director ở luồng escalation). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "final_decision_by_id")
    private Staff finalDecisionBy;

    /** Thời điểm hệ thống phát hiện xung đột; trùng createdAt vì case sinh ngay lúc phát hiện. */
    @Column(name = "detected_at", nullable = false)
    private OffsetDateTime detectedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        detectedAt = createdAt = updatedAt = OffsetDateTime.now();
    }
}
