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
