package com.g105.prms_backend.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.resourcerequest.CreateResourceRequestRequest;
import com.g105.prms_backend.model.dto.resourcerequest.ResourceRequestDto;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResourceRequestService {

    private final HiringRequestRepository hiringRequestRepo;
    private final JobPositionRepository jobPositionRepo;
    private final UserAccountRepository userRepo;

    private StaffMember currentStaff() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED)).getStaff();
    }

    public List<ResourceRequestDto> getRequests(String status) {
        List<HiringRequest> list = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? hiringRequestRepo.findByStatusIgnoreCaseOrderByCreatedAtDesc(status)
                : hiringRequestRepo.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public ResourceRequestDto createRequest(CreateResourceRequestRequest req) {
        JobPosition jobPosition = resolveJobPosition(req);

        String reason = String.format(
                "%s%nƯu tiên: %s%nCần trước: %s%nSkill: %s%nLý do: %s",
                req.getTitle() != null ? req.getTitle() : "",
                req.getPriority() != null ? req.getPriority().toUpperCase() : "MEDIUM",
                req.getNeededBy() != null ? req.getNeededBy().toString() : "N/A",
                (req.getSkills() != null && !req.getSkills().isEmpty())
                        ? req.getSkills().get(0).getSkillName() + " (" + req.getSkills().get(0).getLevel() + ")"
                        : "N/A",
                req.getJustification() != null ? req.getJustification() : "");

        HiringRequest hr = HiringRequest.builder()
                .requestedByRm(currentStaff())
                .jobPosition(jobPosition)
                .quantity(Math.max(req.getHeadcount(), 1))
                .reason(reason)
                .status("PENDING")
                .build();

        return toDto(hiringRequestRepo.save(hr));
    }

    @Transactional
    public void submitRequest(Long id) {
        // hiring_request không có giai đoạn DRAFT — tạo mới đã PENDING sẵn, giữ
        // endpoint
        // này chỉ để không phá vỡ FE hiện có (no-op có kiểm tra tồn tại).
        if (!hiringRequestRepo.existsById(id)) {
            throw new AppException("Không tìm thấy resource request", HttpStatus.NOT_FOUND);
        }
    }

    @Transactional
    public void recallRequest(Long id) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy resource request", HttpStatus.NOT_FOUND));
        hr.setStatus("CANCELLED");
        hiringRequestRepo.save(hr);
    }

    // ── helpers ──────────────────────────────────────────────────────

    private JobPosition resolveJobPosition(CreateResourceRequestRequest req) {
        if (req.getJobPositionId() != null) {
            return jobPositionRepo.findById(req.getJobPositionId())
                    .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc", HttpStatus.NOT_FOUND));
        }

        String needle = (req.getSkills() != null && !req.getSkills().isEmpty())
                ? req.getSkills().get(0).getSkillName()
                : req.getTitle();

        if (needle != null && !needle.isBlank()) {
            String lower = needle.toLowerCase();
            var match = jobPositionRepo.findByActiveTrueOrderByName().stream()
                    .filter(p -> p.getName().toLowerCase().contains(lower) || lower.contains(p.getName().toLowerCase()))
                    .findFirst();
            if (match.isPresent())
                return match.get();
        }

        return jobPositionRepo.findByActiveTrueOrderByName().stream().findFirst()
                .orElseThrow(() -> new AppException(
                        "Chưa có Job Position nào trong dictionary — cần Admin khai báo trước khi tạo Resource Request",
                        HttpStatus.CONFLICT));
    }

    private ResourceRequestDto toDto(HiringRequest hr) {
        return ResourceRequestDto.builder()
                .id(hr.getHiringRequestId())
                .requestedByName(hr.getRequestedByRm() != null ? hr.getRequestedByRm().getFullName() : null)
                .jobPositionName(hr.getJobPosition() != null ? hr.getJobPosition().getName() : null)
                .jobLevelName(hr.getJobLevel() != null ? hr.getJobLevel().getName() : null)
                .quantity(hr.getQuantity())
                .reason(hr.getReason())
                .status(hr.getStatus())
                .decisionReason(hr.getDecisionReason())
                .decidedAt(hr.getDecidedAt())
                .createdAt(hr.getCreatedAt())
                .build();
    }
}
