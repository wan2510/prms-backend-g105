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
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffImportResultDto {

    /** true = validation preview only (UC-14 step 4); nothing was saved. */
    private boolean dryRun;

    private int totalRows;
    private int createdCount;
    private int updatedCount;
    private int failedCount;

    private List<RowError> errors;

    /** Batch id recorded for a confirmed run (TDS ImportBatch); null on preview. */
    private Long importBatchId;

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
