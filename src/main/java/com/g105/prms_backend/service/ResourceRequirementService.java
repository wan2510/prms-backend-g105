package com.g105.prms_backend.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.stream.Collectors;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.dto.requirement.HiringDecisionRequest;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.dto.requirement.HrStatusUpdateRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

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

    // ── BF-08 / FT-16 / FT-17 / SCR-25 / SCR-26 ─────────────────────────────
    // Dùng bởi HiringRequirementController (/api/hiring-requirements), tách
    // riêng khỏi luồng cũ ở trên để không ảnh hưởng tính năng RM đang chạy.

    public HiringRequestDto toDto(HiringRequest hr) {
        return HiringRequestDto.builder()
            .id(hr.getHiringRequestId())
            .jobPositionName(hr.getJobPosition() != null ? hr.getJobPosition().getName() : null)
            .jobLevelName(hr.getJobLevel() != null ? hr.getJobLevel().getName() : null)
            .quantity(hr.getQuantity())
            .reason(hr.getReason())
            .status(hr.getStatus())
            .requestedByName(hr.getRequestedByRm() != null ? hr.getRequestedByRm().getFullName() : null)
            .approvedByDirectorName(hr.getApprovedByDirector() != null ? hr.getApprovedByDirector().getFullName() : null)
            .decisionReason(hr.getDecisionReason())
            .decidedAt(hr.getDecidedAt())
            .createdAt(hr.getCreatedAt())
            .build();
    }

    public List<HiringRequestDto> listDto() {
        return hiringRequestRepo.findAllByOrderByCreatedAtDesc().stream()
            .map(this::toDto).collect(Collectors.toList());
    }

    /** Director duyệt/từ chối (FT-16). Chỉ áp dụng khi đang PENDING. */
    @Transactional
    public HiringRequestDto decide(Long id, HiringDecisionRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu tuyển dụng", HttpStatus.NOT_FOUND));
        if (!"PENDING".equalsIgnoreCase(hr.getStatus())) {
            throw new AppException("Yêu cầu đã được xử lý trước đó, không thể duyệt lại", HttpStatus.CONFLICT);
        }
        hr.setStatus(req.getDecision());
        hr.setDecisionReason(req.getReason());
        hr.setDecidedAt(OffsetDateTime.now());
        hr.setApprovedByDirector(currentStaff());
        hr.setUpdatedAt(OffsetDateTime.now());
        return toDto(hiringRequestRepo.save(hr));
    }

    /** HR cập nhật tiến độ tuyển dụng sau khi đã được duyệt (FT-17, SCR-26). */
    @Transactional
    public HiringRequestDto updateHrStatus(Long id, HrStatusUpdateRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu tuyển dụng", HttpStatus.NOT_FOUND));
        Set<String> allowedFrom = Set.of("APPROVED", "INPROGRESS");
        if (!allowedFrom.contains(hr.getStatus() == null ? "" : hr.getStatus().toUpperCase())) {
            throw new AppException(
                "Chỉ cập nhật được khi yêu cầu đã được Director duyệt (APPROVED/INPROGRESS)",
                HttpStatus.CONFLICT);
        }
        hr.setStatus(req.getStatus());
        hr.setUpdatedAt(OffsetDateTime.now());
        return toDto(hiringRequestRepo.save(hr));
    }
}
