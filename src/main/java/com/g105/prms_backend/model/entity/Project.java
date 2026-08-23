package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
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
 * Dự án phần mềm — đơn vị trung tâm mà cả hệ thống xoay quanh: người được phân
 * bổ vào dự án, task được tạo trong dự án, timesheet chấm công theo dự án, báo
 * cáo tiến độ nộp cho dự án.
 *
 * <p>Mỗi dự án có đúng một PM sở hữu ({@link #ownerPm}); PM đó là người duy
 * nhất được tạo yêu cầu xin nhân sự, tạo task và lập kế hoạch cho dự án của
 * mình. Xoá dự án là xoá mềm qua cờ {@link #deleted}.
 *
 * <p>Trạng thái hợp lệ (ProjectService): ACTIVE | FULFILLED | CANCELLED,
 * mặc định ACTIVE khi không truyền.
 */
@Entity
@Table(name = "project")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Project {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "project_name", nullable = false, length = 250)
    private String projectName;

    /**
     * PM chịu trách nhiệm dự án. Quyền thao tác trên dự án (tạo task, xin
     * người, lập kế hoạch) được kiểm tra bằng cách đối chiếu người đăng nhập
     * với chính cột này.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_pm_id", nullable = false)
    private Staff ownerPm;

    /** ACTIVE | FULFILLED | CANCELLED. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Khoá dự án bên Azure DevOps, chỉ có khi dự án được nối với hệ thống ngoài. */
    @Column(name = "azure_project_key", length = 200)
    private String azureDevopsProjectId;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    /** Mã dự án hiển thị cho người dùng; tự sinh dạng PRJ-xxxxxxxx nếu không nhập. */
    @Column(name = "project_code", nullable = false, length = 50)
    private String projectCode;

    /**
     * Khoá ngoại tới danh mục {@link ProjectType}, nhưng lưu dưới dạng số
     * nguyên thô thay vì quan hệ @ManyToOne — khác với các entity còn lại,
     * nên việc dữ liệu có hợp lệ hay không phụ thuộc hoàn toàn vào tầng service.
     */
    @Column(name = "project_type_id", nullable = false)
    private Integer projectTypeId;

    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)")
    private String description;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    /**
     * Thời điểm PM tự đóng dự án. Hạn hoàn thành (end_date) chỉ là dự đoán, nên PM
     * mới là người chốt đóng dự án; cột này ghi lại lúc đóng để hiển thị. null =
     * dự án chưa đóng (hoặc đã được kích hoạt lại). Cột additive nullable —
     * ddl-auto=update tự thêm, không đổi schema tay.
     */
    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (projectCode == null)
            projectCode = "PRJ-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        if (projectTypeId == null)
            projectTypeId = 1;
    }
}
