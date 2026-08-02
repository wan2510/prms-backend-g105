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
 * SCR-36 Vote Dialog — 1 phiếu bầu của một người trên MỘT phương án
 * (ResolutionProposal) của conflict. Map tới bảng `vote`.
 *
 * SCR-36 (chốt 2026-07-22): vote gắn vào PROPOSAL (không phải chọn 1 resolve_way
 * chung cho cả conflict như thiết kế cũ). Cột `proposal_id` được bổ sung
 * (ddl-auto=update tự thêm; bảng vote trước đây là bảng chết, trống). Cột
 * `resolve_way_id` (NOT NULL sẵn có trong DB) vẫn được set = resolve_way ứng
 * với Resolution Type của proposal (ConflictService.ensureResolveWay) để không
 * phải sửa schema. `decision` = APPROVE | REJECT (spec SCR-36).
 * "Không vote 2 lần trên cùng proposal" enforce ở service.
 *
 * <p>Vai trò trong luồng xử lý xung đột: khi các bên đã đề xuất phương án, RM,
 * PM và TL liên quan bỏ phiếu để chọn cách xử lý. Kết quả kiểm phiếu quyết
 * định conflict được đóng hay phải đẩy lên DIRECTOR.
 *
 * <p>LƯU Ý ÁNH XẠ GIÁ TRỊ: giao diện dùng APPROVE/REJECT nhưng ràng buộc
 * chk_vote_decision của DB chỉ nhận AGREE | DISAGREE | ABSTAIN, nên
 * ConflictService chuyển đổi hai chiều; giá trị không nhận diện được coi là
 * ABSTAIN. Bản ghi chỉ ghi một lần, không có luồng sửa phiếu đã bỏ.
 */
@Entity @Table(name = "vote")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Vote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_id")
    private Long voteId;

    /** Xung đột chứa phương án được bầu; lưu dư để đếm phiếu theo conflict cho nhanh. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_id", nullable = false)
    private ConflictCase conflictCase;

    /** SCR-36 — phương án được bầu. Nullable ở DB để ddl-auto thêm cột an toàn;
     *  service luôn set. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id")
    private ResolutionProposal proposal;

    /** Giữ cột NOT NULL sẵn có; set = resolve_way ứng Resolution Type của proposal. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolve_way_id", nullable = false)
    private ResolveWay resolveWay;

    /** Người bỏ phiếu (RM, PM hoặc TL liên quan tới xung đột). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_staff_id", nullable = false)
    private StaffMember voterStaff;

    /** APPROVE | REJECT (SCR-36 Vote mode); lưu xuống DB thành AGREE | DISAGREE | ABSTAIN. */
    @Column(name = "decision", nullable = false, length = 30)
    private String decision;

    /** Lý do người bỏ phiếu nêu kèm, để RM tổng hợp khi phải escalate lên DIRECTOR. */
    @Column(name = "comment", columnDefinition = "NVARCHAR(MAX)")
    private String comment;

    @Column(name = "voted_at", nullable = false)
    private OffsetDateTime votedAt;

    @PrePersist
    void prePersist() {
        votedAt = OffsetDateTime.now();
    }
}
