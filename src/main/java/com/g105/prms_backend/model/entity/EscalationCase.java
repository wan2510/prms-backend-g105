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
 * Hồ sơ đẩy lên cấp trên (escalation case): khi các bên không tự thống nhất
 * được cách xử lý một {@link ConflictCase}, RM tạo bản ghi này để đưa vụ việc
 * lên DIRECTOR quyết định.
 *
 * <p>Vòng đời (EscalationService):
 * PENDING (RM vừa đẩy lên, conflict gốc chuyển sang trạng thái đã escalate) →
 * DECIDED (DIRECTOR đã ra quyết định, ghi vào {@link #directorDecision} và
 * {@link #decisionRationale}) → CLOSED (đóng hồ sơ, đồng thời đóng luôn
 * conflict case gốc).
 *
 * <p>Mỗi escalation gắn với đúng một conflict case; đây là bước cuối của luồng
 * xử lý xung đột nên không có nhánh quay ngược lại.
 */
@Entity
@Table(name = "escalation_case")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EscalationCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "escalation_case_id")
    private Long escalationCaseId;

    /** Xung đột gốc được đẩy lên; đóng escalation thì cũng đóng conflict này. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false)
    private ConflictCase conflictCase;

    /** RM đứng tên đẩy vụ việc lên DIRECTOR. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_rm_id")
    private StaffMember createdByRm;

    /** Phương án RM khuyến nghị DIRECTOR chọn (lấy theo Resolution Type của proposal). */
    @Column(name = "recommended_option", length = 100)
    private String recommendedOption;

    /** Tổng hợp của RM về diễn biến thảo luận và kết quả bỏ phiếu, làm căn cứ cho DIRECTOR. */
    @Column(name = "final_analysis", columnDefinition = "NVARCHAR(MAX)")
    private String finalAnalysis;

    /** Nội dung quyết định của DIRECTOR — chốt cách xử lý xung đột. */
    @Column(name = "director_decision", columnDefinition = "NVARCHAR(MAX)")
    private String directorDecision;

    /** Lý do đằng sau quyết định, lưu lại để giải trình về sau. */
    @Column(name = "decision_rationale", columnDefinition = "NVARCHAR(MAX)")
    private String decisionRationale;

    @Column(name = "decision_at")
    private OffsetDateTime decisionAt;

    /** PENDING | DECIDED | CLOSED. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (status == null)
            status = "PENDING";
    }
}
