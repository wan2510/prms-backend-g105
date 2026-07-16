package com.g105.prms_backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/**
 * DB-SYNC: replaces the old ResourcePlan-based service. Persists against
 * `hiring_request` (see HiringRequest entity for the full mapping notes).
 * chk_hrq_status only allows PENDING/APPROVED/REJECTED/CANCELLED/FULFILLED,
 * so the old DRAFT/SUBMITTED two-stage workflow is simplified: both map to
 * PENDING (submit() is a no-op once created; recall() also keeps PENDING).
 */
@Service
@RequiredArgsConstructor
public class ResourceRequirementService {

    private final HiringRequestRepository hiringRequestRepo;
    private final JobPositionRepository jobPositionRepo;
    private final UserAccountRepository userRepo;

    private com.g105.prms_backend.model.entity.StaffMember currentStaff() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED)).getStaff();
    }

    public List<HiringRequest> getRequirements(String status) {
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            return hiringRequestRepo.findByStatusIgnoreCaseOrderByCreatedAtDesc(status);
        }
        return hiringRequestRepo.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public HiringRequest createRequirement(CreateResourceRequirementRequest req) {
        if (req.getJobPositionId() == null) {
            throw new AppException("jobPositionId là bắt buộc (hiring_request.job_position_id NOT NULL)", HttpStatus.BAD_REQUEST);
        }
        var jobPosition = jobPositionRepo.findById(req.getJobPositionId())
            .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc", HttpStatus.NOT_FOUND));

        String reason = String.format(
            "%s%nƯu tiên: %s%nCần trước: %s%nLý do: %s",
            req.getTitle() != null ? req.getTitle() : "",
            req.getPriority() != null ? req.getPriority().toUpperCase() : "MEDIUM",
            req.getNeededBy() != null ? req.getNeededBy().toString() : "N/A",
            req.getJustification() != null ? req.getJustification() : "");

        HiringRequest hr = HiringRequest.builder()
            .requestedByRm(currentStaff())
            .jobPosition(jobPosition)
            .quantity(Math.max(req.getHeadcount(), 1))
            .reason(reason)
            .status("PENDING")
            .build();

        return hiringRequestRepo.save(hr);
    }

    @Transactional
    public void submitRequirement(Long id) {
        // hiring_request has no DRAFT stage; creation already sets PENDING, so this is a no-op
        // kept only to preserve the existing API surface.
        if (!hiringRequestRepo.existsById(id)) {
            throw new AppException("Không tìm thấy bản ghi yêu cầu tuyển dụng", HttpStatus.NOT_FOUND);
        }
    }

    @Transactional
    public void recallRequirement(Long id) {
        HiringRequest hr = hiringRequestRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy bản ghi yêu cầu tuyển dụng", HttpStatus.NOT_FOUND));
        hr.setStatus("CANCELLED");
        hiringRequestRepo.save(hr);
    }
}
