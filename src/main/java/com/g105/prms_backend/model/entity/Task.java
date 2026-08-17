package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * BF-03 / FT-23 — Task nội bộ PRMS (nguồn chuẩn), có liên kết tuỳ chọn tới một
 * Work Item trên Azure DevOps (mô hình hybrid). Bảng mới `task` sẽ được
 * ddl-auto=update tạo khi khởi động; đặt tên cột tường minh (snake_case) cho
 * khớp quy ước schema hiện có.
 *
 * <p>Ý nghĩa nghiệp vụ: đơn vị công việc nhỏ nhất được giao cho một nhân viên.
 * PM của dự án là người tạo task và giao việc; nhân viên nhận việc, làm, rồi
 * nộp lại; TL/PM xác nhận hoàn thành.
 *
 * <p>Vòng đời (TaskWorkflowService, khớp chk_task_status):
 * PENDING (vừa giao, chờ nhận) → RECEIVED (staff đã nhận) → SUBMITTED (staff
 * báo xong) → FULFILLED khi được duyệt, hoặc quay về REQUESTING kèm
 * {@link #reviewNote} khi bị trả lại để staff sửa và nộp lại. CANCELLED dành
 * cho task bị huỷ.
 *
 * <p>Task nối với dự án (bắt buộc), và tuỳ chọn nối với {@link ProjectMilestone} và
 * {@link ProjectScope} để biết công việc phục vụ mốc nào và nằm trong phạm vi
 * nào. Task cũng có thể là đích của một {@link AllocationRequest} khi PM xin
 * người cho đúng một đầu việc cụ thể.
 */
@Entity
@Table(name = "task")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "task_id")
    private Long taskId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /**
     * Staff được giao (tuỳ chọn). Null nghĩa là task đã lập nhưng chưa có
     * người làm — PM thường xin nhân sự rồi mới gán vào đây.
     */
    @ManyToOne
    @JoinColumn(name = "assigned_staff_id")
    private Staff assignedStaff;

    /** Mốc bàn giao mà task này đóng góp vào (tuỳ chọn). */
    @ManyToOne
    @JoinColumn(name = "milestone_id")
    private ProjectMilestone milestone;

    /** Scope item tùy chọn của cùng project (BF-03). */
    @ManyToOne
    @JoinColumn(name = "scope_id")
    private ProjectScope scope;

    // NVARCHAR để lưu Unicode (tiếng Việt); varchar mặc định của SQL Server làm
    // ký tự có dấu biến thành '?'.
    @Column(name = "title", nullable = false, columnDefinition = "NVARCHAR(300)")
    private String title;

    @Column(name = "description", columnDefinition = "NVARCHAR(2000)")
    private String description;

    /** PENDING | RECEIVED | REQUESTING | CHECKED | SUBMITTED | FULFILLED | CANCELLED
     *  (khớp DB CHECK chk_task_status). */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Id Work Item bên Azure DevOps nếu đã sync. */
    @Column(name = "azure_work_item_id")
    private Long azureWorkItemId;

    /** NOT_SYNCED | SYNCED | FAILED. */
    @Column(name = "azure_sync_status", length = 30)
    private String azureSyncStatus;

    /** Mức ưu tiên; mặc định MEDIUM khi PM không chọn. */
    @Column(name = "priority", nullable = false, length = 20)
    private String priority;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /**
     * Tổng số giờ kế hoạch để hoàn thành task này.
     *
     * <p>Đây là dữ liệu gốc để tính mức chiếm dụng nguồn lực: giờ kế hoạch được
     * chia đều cho các ngày công trong khoảng [startDate, dueDate], rồi quy ra
     * phần trăm của một ngày làm việc 8 giờ. Xem
     * {@code EffortCalculationService#effortPercentOf}.
     *
     * <p>Cột để nullable ở tầng CSDL vì các task tạo trước khi có tính năng này
     * chưa có số liệu, nhưng tầng nghiệp vụ BẮT BUỘC phải khai khi tạo hoặc sửa
     * task. Task thiếu giờ kế hoạch sẽ đóng góp 0% vào tải của nhân sự, khiến
     * bảng điều khiển báo người đó rảnh trong khi thực tế đang có việc.
     */
    @Column(name = "planned_hours", precision = 6, scale = 2)
    private BigDecimal plannedHours;

    /**
     * BF-03 (step 9): kỹ năng & cấp bậc yêu cầu để làm task (docs: "skill, level").
     * Lưu id thô tới danh mục SkillSet / JobLevel (giống project_type_id) — cột
     * additive nullable, Hibernate ddl-auto=update tự thêm.
     */
    @Column(name = "required_skill_id")
    private Integer requiredSkillId;

    @Column(name = "job_level_id")
    private Integer jobLevelId;

    /**
     * PM đã tạo task, lưu dạng id thô chứ không phải quan hệ @ManyToOne tới
     * {@link Staff} như các khoá ngoại còn lại của entity này.
     */
    @Column(name = "created_by_pm_id")
    private Integer createdByPmId;

    /** Workflow xác nhận hoàn thành (màn Timesheet): lý do TL từ chối, hiển thị lại cho Staff. */
    @Column(name = "review_note", columnDefinition = "NVARCHAR(500)")
    private String reviewNote;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = OffsetDateTime.now();
        if (status == null) status = "PENDING";
        if (priority == null) priority = "MEDIUM";
        if (azureSyncStatus == null) azureSyncStatus = "NOT_SYNCED";
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
