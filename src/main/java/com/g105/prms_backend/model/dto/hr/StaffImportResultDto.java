package com.g105.prms_backend.model.dto.hr;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-14 steps 4 & 7 — preview / result summary: rows created, updated, failed,
 * with row-level error messages for HR to fix and re-upload.
 *
 * <p>Backend trả về cho HR trong luồng nhập hồ sơ nhân viên từ file Excel/CSV:
 * lần gọi đầu với chế độ xem trước để HR soát lỗi, lần gọi sau khi HR xác nhận thì
 * dữ liệu mới thực sự được ghi. Dòng lỗi không chặn cả file — các dòng hợp lệ vẫn
 * được xử lý, HR sửa riêng những dòng lỗi rồi tải lên lại.</p>
 *
 * <p>Endpoint: POST /api/hr/staff/import?dryRun= — chỉ HR.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffImportResultDto {

    /** true = validation preview only (UC-14 step 4); nothing was saved. */
    private boolean dryRun;

    /** Tổng số dòng dữ liệu đọc được (không tính dòng tiêu đề). */
    private int totalRows;
    /** Số dòng tạo hồ sơ mới. */
    private int createdCount;
    /** Số dòng khớp nhân viên đã có nên được cập nhật thay vì tạo mới. */
    private int updatedCount;
    /** Số dòng bị loại; luôn bằng số phần tử của danh sách errors. */
    private int failedCount;

    private List<RowError> errors;

    /**
     * Batch id recorded for a confirmed run (TDS ImportBatch); null on preview.
     * Mỗi lần nhập thật đều lưu một bản ghi lô nhập kèm nhật ký lỗi để truy vết sau này.
     */
    private Long importBatchId;

    /** Lỗi của một dòng trong file, đủ thông tin để HR mở đúng dòng đó sửa lại. */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RowError {
        /** 1-based data row number (excluding the header row). */
        private int row;
        private String employeeCode;
        private String error;
    }
}
