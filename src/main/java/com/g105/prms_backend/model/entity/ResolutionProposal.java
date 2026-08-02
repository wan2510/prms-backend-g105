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
 * Phương án xử lý (resolution proposal) do RM, PM hoặc TL đề xuất cho một
 * {@link ConflictCase}. Một xung đột có thể có nhiều phương án cạnh tranh nhau.
 *
 * <p>Sau khi phương án được đưa ra, các bên liên quan bỏ phiếu bằng
 * {@link Vote} gắn trực tiếp vào phương án đó. Chừng nào còn phương án ở trạng
 * thái chờ thì conflict chưa được đóng; nếu không bên nào thống nhất, RM đẩy
 * vụ việc lên DIRECTOR qua {@link EscalationCase}.
 *
 * <p>LƯU Ý: {@link #responseStatus} lưu dạng PascalCase ("Pending",
 * "Accepted", "Rejected"), khác quy ước chữ hoa của phần lớn cột status trong
 * hệ thống, nên phải so sánh đúng kiểu viết này.
 */
@Entity
@Table(name = "resolution_proposal")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResolutionProposal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "proposal_id")
    private Long proposalId;

    /** Xung đột mà phương án này nhắm tới giải quyết. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conflict_case_id", nullable = false)
    private ConflictCase conflictCase;

    /** Người đề xuất — thuộc một trong các vai trò RM, PM, TL liên quan tới xung đột. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by_id", nullable = false)
    private StaffMember proposedBy;

    /**
     * Loại phương án (Resolution Type) do người đề xuất chọn. Giá trị này còn
     * được dùng làm code để tra/tự tạo bản ghi {@link ResolveWay} tương ứng
     * cho mỗi phiếu bầu.
     */
    @Column(name = "option_type", nullable = false, length = 100)
    private String optionType;

    /** Diễn giải chi tiết phương án để các bên có căn cứ bỏ phiếu. */
    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)")
    private String description;

    /** Pending | Accepted | Rejected — chú ý kiểu viết PascalCase. */
    @Column(name = "response_status", nullable = false, length = 30)
    private String responseStatus;

    /** Người chốt chấp nhận hoặc bác bỏ phương án. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responded_by_id")
    private StaffMember respondedBy;

    @Column(name = "responded_at")
    private OffsetDateTime respondedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (responseStatus == null)
            responseStatus = "Pending";
    }
}
