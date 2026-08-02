package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-14 (Import List Staff) — TDS entity "ImportBatch" [FT-14, FT-20].
 * One row per confirmed import run; error_log holds the per-row error report
 * (JSON) that HR can download after the run (UC-14 step 7).
 *
 * <p>Ý nghĩa nghiệp vụ: HR nhập danh sách nhân viên hàng loạt từ file bảng
 * tính thay vì gõ tay từng người. Mỗi lần bấm xác nhận import sinh đúng một
 * bản ghi ở đây, đóng vai trò biên lai: đã đọc bao nhiêu dòng, tạo mới bao
 * nhiêu, cập nhật bao nhiêu, bỏ qua bao nhiêu và vì sao. Bản ghi chỉ ghi một
 * lần, không có luồng sửa hay xoá.
 */
@Entity
@Table(name = "import_batch")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "batch_id")
    private Long batchId;

    /** HR account that ran the import. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "imported_by_id", nullable = false)
    private UserAccount importedBy;

    @Column(name = "source_filename", length = 500)
    private String sourceFilename;

    /**
     * Thống kê kết quả một lần chạy: tổng số dòng đọc được, số nhân viên tạo
     * mới, số nhân viên đã có sẵn và được cập nhật lại, số dòng bị bỏ qua vì
     * lỗi dữ liệu. HR đối chiếu bốn con số này để biết đợt import có sạch không.
     */
    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "created_count", nullable = false)
    private int createdCount;

    @Column(name = "updated_count", nullable = false)
    private int updatedCount;

    @Column(name = "failed_count", nullable = false)
    private int failedCount;

    /** JSON array of {row, error} entries for skipped rows. */
    @Lob
    @Column(name = "error_log")
    private String errorLog;

    @Column(name = "imported_at", nullable = false)
    private OffsetDateTime importedAt;

    @PrePersist
    void prePersist() {
        if (importedAt == null) {
            importedAt = OffsetDateTime.now();
        }
    }
}
