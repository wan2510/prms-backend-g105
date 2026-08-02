package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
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
 * Phân bổ nhân sự thực tế: một nhân viên tham gia một dự án với một tỉ lệ công
 * suất trong một khoảng thời gian. Map bảng `allocation` (tên class là
 * Assignment nhưng bảng vẫn giữ tên allocation theo schema gốc).
 *
 * <p>Đây là bảng "sự thật" về workload: mọi phép tính nhân viên đang bận bao
 * nhiêu phần trăm, có bị over-allocation hay không, kho nguồn lực còn ai rảnh,
 * đều cộng dồn {@link #allocationPercent} của các dòng ở bảng này.
 *
 * <p>Bản ghi được sinh ra khi PM duyệt một {@link AllocationRequest} — lúc đó
 * AllocationRequestService chèn thẳng bằng native SQL với status CONFIRMED
 * (native vì entity này không map cột task_id). Ngoài ra vẫn còn dữ liệu cũ
 * được tạo trực tiếp không qua yêu cầu nào.
 *
 * <p>Giá trị status dùng trong các truy vấn của AssignmentRepository:
 * Proposed (đề xuất, chưa hiệu lực) | Confirmed | Active (hai giá trị này đều
 * được coi là "đang hiệu lực" khi tính workload) | COMPLETED (đóng lại khi
 * task liên quan hoàn tất). LƯU Ý: dữ liệu tồn tại cả dạng PascalCase
 * ('Confirmed') lẫn chữ hoa ('CONFIRMED'), nên các query phải so sánh
 * không phân biệt hoa thường.
 */
@Entity
@Table(name = "allocation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Assignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "allocation_id")
    private Long assignmentId;

    /** Nhân viên được phân bổ; một người có thể có nhiều dòng cùng lúc ở nhiều dự án. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false)
    private StaffMember staff;

    /** Dự án nhận người. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /**
     * Request đã được PM duyệt tạo ra allocation này. Null là allocation legacy/direct
     * và không đủ điều kiện để PM giao task theo SCR-30.
     */
    @Column(name = "allocation_request_id")
    private Long allocationRequestId;

    /**
     * Tỉ lệ công suất nhân viên dành cho dự án này. Tổng của các dòng đang
     * hiệu lực có khoảng thời gian giao nhau vượt 100 nghĩa là người đó bị
     * over-allocation và hệ thống sẽ sinh conflict case.
     */
    @Column(name = "effort_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal allocationPercent;

    /**
     * Khoảng hiệu lực của phân bổ. Hai dòng chỉ chồng workload lên nhau khi
     * khoảng thời gian của chúng giao nhau, nên hai cột này bắt buộc có.
     */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** Proposed | Confirmed | Active | COMPLETED — xem ghi chú hoa/thường ở JavaDoc class. */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    // Cần cho AllocationService (theo dõi đồng bộ Azure DevOps) - đã bị thiếu ở bản entity hiện tại.
    // Phân bổ sinh từ allocation request được đánh NOT_REQUIRED vì không cần đẩy sang Azure DevOps.
    @Column(name = "azure_sync_status", length = 30)
    private String azureSyncStatus;

    /** Xoá mềm: dòng bị loại khỏi mọi phép tính workload nhưng vẫn lưu lịch sử. */
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
