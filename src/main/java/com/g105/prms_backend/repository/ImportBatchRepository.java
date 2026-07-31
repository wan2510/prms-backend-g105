package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ImportBatch;

/**
 * Truy vấn lô import hồ sơ nhân sự (import batch) — mỗi bản ghi là một lần HR
 * nạp file danh sách nhân viên, giữ lại để tra cứu lịch sử và kết quả nạp.
 */
public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

    List<ImportBatch> findAllByOrderByImportedAtDesc();
}
