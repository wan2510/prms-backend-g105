package com.g105.prms_backend.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.EscalationCase;

/**
 * Truy vấn escalation case — hồ sơ đẩy lên DIRECTOR khi các bên không bỏ phiếu
 * thống nhất được cách giải quyết một conflict case. Trạng thái: PENDING →
 * DECIDED → CLOSED. Một conflict case có thể bị đẩy lên nhiều lần nên
 * findByConflictCase_ConflictCaseId trả về danh sách chứ không phải một bản ghi.
 */
public interface EscalationCaseRepository extends JpaRepository<EscalationCase, Long> {
    List<EscalationCase> findByStatusOrderByCreatedAtDesc(String status);
    List<EscalationCase> findAllByOrderByCreatedAtDesc();
    List<EscalationCase> findByConflictCase_ConflictCaseId(Long conflictCaseId);
}
