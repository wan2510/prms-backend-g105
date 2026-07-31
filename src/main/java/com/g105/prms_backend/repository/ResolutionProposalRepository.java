package com.g105.prms_backend.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.ResolutionProposal;

/**
 * Truy vấn resolution proposal — các phương án RM/PM/TL đề xuất để gỡ một
 * conflict case, sau đó các bên bỏ phiếu chọn.
 * Danh sách xếp theo createdAt tăng dần để giữ đúng thứ tự đề xuất khi hiển thị.
 */
public interface ResolutionProposalRepository extends JpaRepository<ResolutionProposal, Long> {
    List<ResolutionProposal> findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(Long conflictCaseId);
    Optional<ResolutionProposal> findById(Long id);
}
