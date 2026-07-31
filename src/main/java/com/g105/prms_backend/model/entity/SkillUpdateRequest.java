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
 * UC-05 (Send Skill Update Request), UC-52 (View List), UC-16 (Update Skill for
 * Staff), UC-17 (Send Skill Evaluation Result) — TDS entity "SkillRequest",
 * SCR-05/13/14/15.
 *
 * Lifecycle: PENDING → SCHEDULED (TL schedules evaluation, UC-15)
 *            → REVIEWED (TL records result, UC-17)
 *            → COMPLETED | REJECTED (HR decision, UC-16).
 *
 * <p>Ý nghĩa nghiệp vụ: nhân viên tự thấy mình đã giỏi lên ở một kỹ năng và
 * xin công nhận mức mới. Khi yêu cầu còn PENDING thì chính nhân viên được sửa
 * hoặc huỷ. Sau đó TEAM_LEAD mở buổi kiểm tra ({@link EvaluationSchedule}),
 * chấm kết quả, rồi HR mới là người chốt có nâng cấp bậc/ghi nhận kỹ năng vào
 * hồ sơ nhân viên hay không.
 *
 * <p>LƯU Ý VỀ ÁNH XẠ TRẠNG THÁI: tên trạng thái trong luồng nghiệp vụ không
 * trùng giá trị lưu trong DB. Ràng buộc chk_sur_status chỉ cho phép
 * PENDING | TESTING | PASSED | NOT_PASSED | CANCELLED, nên cả hai bước
 * "đã lên lịch" và "đã có kết quả" đều lưu chung là TESTING; muốn phân biệt
 * thì xem {@link #assessedAt} đã có giá trị hay chưa. Bảng ánh xạ đầy đủ nằm ở
 * các hằng số SKILL_REQ_* trong util/HrStatus.
 *
 * <p>Nếu buổi đánh giá bị nhân viên từ chối hoặc TL huỷ, yêu cầu quay lại
 * PENDING để xếp lịch lần khác.
 */
@Entity
@Table(name = "skill_update_request")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillUpdateRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "skill_update_request_id")
    private Long skillRequestId;

    /** Requesting staff member (UC-05 BR-01: max one PENDING per skill). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    /** Skill the request refers to; must be an active dictionary entry. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skillset skillset;

    /** Target proficiency/job level requested — BẮT BUỘC (khớp DB target_level_id NOT NULL). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_level_id", nullable = false)
    private JobLevel requestedLevel;

    @Column(name = "justification", length = 500, nullable = false)
    private String justification;

    /** Supporting evidence link/file reference (UC-05 request fields, max 255). */
    @Column(name = "evidence", length = 255)
    private String evidence;

    /** PENDING | TESTING | PASSED | NOT_PASSED | CANCELLED — xem ghi chú ánh xạ ở JavaDoc class. */
    @Column(name = "status", length = 30, nullable = false)
    private String status;

    // ── Teamlead evaluation result (UC-17) ──────────────────────────────

    /** Cấp bậc TL chấm được sau buổi kiểm tra, có thể thấp hơn mức nhân viên xin. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessed_level_id")
    private JobLevel assessedLevel;

    @Column(name = "tl_comment", length = 500)
    private String tlComment;

    /** UPGRADE | NO_CHANGE | NEEDS_TRAINING (UC-17 request fields). */
    @Column(name = "recommendation", length = 30)
    private String recommendation;

    /** TL đã chấm; là teamlead của team mà nhân viên thuộc về. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessed_by_tl_id")
    private StaffMember assessedBy;

    /**
     * Thời điểm TL ghi kết quả. Ngoài vai trò mốc thời gian, cột này còn là
     * cách duy nhất để phân biệt "đã lên lịch" với "đã có kết quả", vì cả hai
     * bước đều lưu status = TESTING.
     */
    @Column(name = "assessed_at")
    private OffsetDateTime assessedAt;

    // ── HR decision (UC-16) ─────────────────────────────────────────────

    /** Nhận xét của HR khi chốt, đặc biệt là lý do không công nhận. */
    @Column(name = "hr_comment", length = 300)
    private String hrComment;

    /** HR ra quyết định cuối cùng — chỉ HR mới được cập nhật kỹ năng vào hồ sơ nhân viên. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_id")
    private StaffMember decidedBy;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    // ── Audit / soft delete (Soft Deletion Policy, TDS) ─────────────────

    @Column(name = "deleted", nullable = false, columnDefinition = "bit not null default 0")
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = "PENDING";
        }
    }
}
