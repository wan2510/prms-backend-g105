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
 * — Yêu cầu nguồn lực (allocation request). Map bảng
 * `allocation_request` (chk_ar_status). Là entity mới, không đụng entity
 * Allocation sẵn có.
 *
 * <p>
 * Ý nghĩa nghiệp vụ: một PM cần thêm người cho dự án của mình thì tạo ra
 * một bản ghi ở bảng này, mô tả "cần bao nhiêu người, ở vị trí/cấp bậc nào,
 * kỹ năng gì, trong khoảng thời gian nào, chiếm bao nhiêu phần trăm công
 * suất". Bản ghi là hồ sơ theo dõi cả cuộc thương lượng giữa PM và TEAM_LEAD,
 * chứ không phải kết quả cuối cùng — kết quả (người thực sự được gắn vào dự
 * án) nằm ở bảng `allocation` (entity {@link Allocation}).
 *
 * <p>
 * Vòng đời (theo AllocationRequestService, khớp chk_ar_status):
 * <ul>
 * <li>PM tạo → SUBMITTED. Khi còn SUBMITTED/PENDING thì PM vẫn sửa hoặc
 * huỷ (CANCELLED) được.</li>
 * <li>TL chọn ứng viên và gửi lại → REVIEWED. TL vẫn đổi được ứng viên
 * khi bản ghi còn ở REVIEWED.</li>
 * <li>PM duyệt → ALLOCATED: đây là lúc hệ thống thật sự sinh dòng
 * allocation cho ứng viên và chạy kiểm tra over-allocation.</li>
 * <li>PM từ chối → quay lại SUBMITTED (KHÔNG có trạng thái REJECTED riêng)
 * để TL đề xuất người khác.</li>
 * <li>TL báo không xếp được người → CONFLICTED, kèm {@link #conflictId}.</li>
 * </ul>
 * PENDING và FULFILLED nằm trong ràng buộc CHECK của DB (dữ liệu cũ / bước
 * đóng yêu cầu) nhưng luồng hiện tại không tự sinh ra hai giá trị này.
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

    /** Dự án đang thiếu người — luôn là dự án mà PM gửi yêu cầu đứng tên sở hữu. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Task cụ thể cần người (tuỳ chọn, dữ liệu cũ). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    private Task task;

    /**
     * Cột mốc (milestone) của dự án mà yêu cầu nguồn lực này phục vụ (tuỳ chọn).
     * Yêu cầu nguồn lực gắn vào DỰ ÁN; milestone/scope chỉ để nêu rõ phần việc
     * cần người. Nullable; ddl-auto tự thêm cột milestone_id.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "milestone_id")
    private ProjectMilestone milestone;

    /**
     * Hạng mục phạm vi (scope item) của dự án mà yêu cầu phục vụ (tuỳ chọn).
     * Nullable; ddl-auto tự thêm cột scope_id.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scope_id")
    private ProjectScope scope;

    /** PM đứng tên yêu cầu; là người duy nhất được sửa/huỷ/duyệt bản ghi này. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by_pm_id", nullable = false)
    private Staff requestedByPm;

    /**
     * Ứng viên do TL đề xuất. Null khi yêu cầu mới tạo và chưa có TL nào chọn
     * người; được ghi đè mỗi lần TL đổi ứng viên trong lúc còn REVIEWED.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_staff_id")
    private Staff requestedStaff;

    /** TL đã xử lý yêu cầu. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_tl_id")
    private Staff reviewedByTl;

    /** Vị trí công việc cần tuyển cho dự án (tra từ danh mục job_position). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id")
    private JobPosition jobPosition;

    /** Cấp bậc tối thiểu PM mong muốn (danh mục job_level). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    /** Kỹ năng yêu cầu (tuỳ chọn). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "allocation_request_skill", joinColumns = @JoinColumn(name = "allocation_request_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private Set<SkillSet> requiredSkills = new HashSet<>();

    /** Số người cần cho vị trí này; mặc định 1 nếu PM không nhập. */
    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    /**
     * Phần trăm công suất mà mỗi người được phân bổ sẽ dành cho dự án này.
     * Đây là con số được cộng dồn khi hệ thống kiểm tra một nhân viên có bị
     * quá tải (>100%) hay không, và được chép nguyên sang dòng allocation
     * khi PM duyệt.
     */
    @Column(name = "effort_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal effortPercent;

    /** Khoảng thời gian cần người — dùng để dò trùng lịch và tính workload. */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /**
     * chk_ar_status:
     * PENDING|SUBMITTED|REVIEWED|ALLOCATED|CONFLICTED|CANCELLED|FULFILLED
     */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Ghi chú PM gửi kèm khi tạo yêu cầu (bối cảnh, mức độ gấp...). */
    @Column(name = "request_note", columnDefinition = "NVARCHAR(MAX)")
    private String requestNote;

    /**
     * Ghi chú của phía xử lý: TL giải thích vì sao chọn ứng viên đó, hoặc PM
     * nêu lý do từ chối để TL biết đường đề xuất người khác.
     */
    @Column(name = "review_note", columnDefinition = "NVARCHAR(MAX)")
    private String reviewNote;

    /**
     * Trỏ tới conflict nếu TL raise (lưu id đơn giản, tránh phụ thuộc entity
     * conflict).
     */
    @Column(name = "conflict_id")
    private Long conflictId;

    /**
     * Khoá GOM NHÓM các yêu cầu con sinh ra từ CÙNG MỘT lần PM tạo (một yêu cầu
     * nhiều vị trí × nhiều người được tách thành nhiều bản ghi 1-người). Tất cả bản
     * ghi con chia sẻ groupId = id của bản ghi con đầu tiên. Nhờ đó RM xem được cả
     * "giỏ" ứng viên của một yêu cầu và hệ thống ĐẾM số lượng tuyển theo trạng thái
     * (requested/approved/proposed/rejected/remaining) trong từng nhóm+vị trí.
     * Nullable cho dữ liệu cũ; ddl-auto tự thêm cột.
     */
    @Column(name = "group_id")
    private Long groupId;

    /** Số thứ tự VỊ TRÍ trong nhóm (mỗi "dòng nhu cầu" của PM là một vị trí). */
    @Column(name = "position_no")
    private Integer positionNo;

    /** Xoá mềm: yêu cầu bị ẩn khỏi mọi danh sách nhưng vẫn giữ để truy vết. */
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    /** Yêu cầu mới luôn bắt đầu ở SUBMITTED, tức là đang chờ TL chọn ứng viên. */
    @PrePersist
    void onCreate() {
        if (createdAt == null)
            createdAt = OffsetDateTime.now();
        if (status == null)
            status = "SUBMITTED";
        if (quantity == null)
            quantity = 1;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
