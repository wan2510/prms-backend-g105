package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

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
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Yêu cầu tuyển dụng: khi kho nguồn lực không còn ai phù hợp và rảnh để đáp
 * ứng nhu cầu của một dự án, RM lập bản ghi này để đề nghị tuyển người mới.
 *
 * <p>Vòng đời (ResourceRequirementService):
 * PENDING (RM vừa tạo) → APPROVED hoặc REJECTED do DIRECTOR quyết định vì
 * việc tuyển thêm người là quyết định ngân sách → FULFILLED khi HR báo đã
 * tuyển đủ. RM có thể huỷ (CANCELLED) khi bản ghi còn PENDING.
 * Chỉ yêu cầu đang ở APPROVED mới được HR chuyển sang FULFILLED.
 *
 * <p>Khác với {@link AllocationRequest} (xin người đã có sẵn trong công ty),
 * bảng này là đầu vào cho HR đi tuyển người chưa tồn tại trong hệ thống.
 */
@Entity
@Table(name = "hiring_request")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HiringRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hiring_request_id")
    private Long hiringRequestId;

    /** RM lập yêu cầu; cũng là người duy nhất được huỷ khi còn PENDING. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by_rm_id", nullable = false)
    private StaffMember requestedByRm;

    /** DIRECTOR ra quyết định; null khi yêu cầu chưa được xét hoặc bị RM huỷ. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_director_id")
    private StaffMember approvedByDirector;

    /** Vị trí cần tuyển — bắt buộc vì đây là thứ HR dùng để mở tin tuyển dụng. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id", nullable = false)
    private JobPosition jobPosition;

    /** Cấp bậc mong muốn; ảnh hưởng tới mức lương nên DIRECTOR cân nhắc khi duyệt. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    // UC-49 BR-01: the request must reference at least one Skillset. Maps the
    // pre-existing `hiring_request_skill` table that was documented in the class
    // comment above as intentionally unmapped — now required by the UCS.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "hiring_request_skill", joinColumns = @JoinColumn(name = "hiring_request_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private java.util.Set<Skillset> requiredSkills = new java.util.HashSet<>();

    /** Số người cần tuyển cho vị trí này. */
    @Column(name = "quantity", nullable = false)
    private int quantity;

    /**
     * Lý do RM đề nghị tuyển. Ngoài phần mô tả tự do, service còn nhét thêm
     * mức độ ưu tiên (mặc định MEDIUM) vào chuỗi này vì DB không có cột
     * priority riêng.
     */
    @Column(name = "reason", columnDefinition = "NVARCHAR(MAX)")
    private String reason;

    /** PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Giải trình của DIRECTOR khi duyệt hoặc từ chối cấp ngân sách tuyển dụng. */
    @Column(name = "decision_reason", columnDefinition = "NVARCHAR(MAX)")
    private String decisionReason;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
