package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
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
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED)).getStaff();
    }

    public List<ResourceRequestDto> getRequests(String status) {
        List<HiringRequest> list = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? hiringRequestRepo.findByStatusIgnoreCaseOrderByCreatedAtDesc(status)
                : hiringRequestRepo.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public ResourceRequestDto createRequest(CreateResourceRequestRequest req) {
        HiringRequest hr = HiringRequest.builder()
                .requestedByRm(currentStaff())
                .jobPosition(resolveJobPosition(req))
                .quantity(Math.max(req.getHeadcount(), 1))
                .reason(foldReason(req))
                .status("PENDING")
                .build();

        return toDto(hiringRequestRepo.save(hr));
    }

    /**
     * RM sửa lại phiếu của mình khi Director chưa quyết (PENDING). Trước đây chỉ có
     * thu hồi rồi tạo lại — mất luôn dấu vết phiếu gốc.
     */
    @Transactional
    public ResourceRequestDto updateRequest(Long id, CreateResourceRequestRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy resource request",
                        HttpStatus.NOT_FOUND));
        if (!"PENDING".equalsIgnoreCase(hr.getStatus())) {
            throw new AppException(
                    "Chỉ sửa được yêu cầu đang chờ Director duyệt (PENDING).",
                    HttpStatus.CONFLICT);
        }
        StaffMember me = currentStaff();
        if (hr.getRequestedByRm() == null
                || !hr.getRequestedByRm().getStaffId().equals(me.getStaffId())) {
            throw new AppException("Bạn chỉ sửa được yêu cầu do chính mình tạo",
                    HttpStatus.FORBIDDEN);
        }

        hr.setJobPosition(resolveJobPosition(req));
        hr.setQuantity(Math.max(req.getHeadcount(), 1));
        hr.setReason(foldReason(req));
        hr.setUpdatedAt(OffsetDateTime.now());
        return toDto(hiringRequestRepo.save(hr));
    }

    /**
     * hiring_request không có cột riêng cho title/priority/neededBy/skill nên gộp
     * hết vào `reason`. Dùng chung cho create và update để 2 luồng không lệch format.
     */
    private String foldReason(CreateResourceRequestRequest req) {
        return String.format(
                "%s%nƯu tiên: %s%nCần trước: %s%nSkill: %s%nLý do: %s",
                req.getTitle() != null ? req.getTitle() : "",
                req.getPriority() != null ? req.getPriority().toUpperCase() : "MEDIUM",
                req.getNeededBy() != null ? req.getNeededBy().toString() : "N/A",
                (req.getSkills() != null && !req.getSkills().isEmpty())
                        ? req.getSkills().get(0).getSkillName() + " (" + req.getSkills().get(0).getLevel() + ")"
                        : "N/A",
                req.getJustification() != null ? req.getJustification() : "");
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

    /**
     * RM thu hồi phiếu xin tuyển. CHỈ cho phép khi phiếu còn đang chờ Director
     * (PENDING). Trước đây không kiểm tra trạng thái nên gọi thẳng API có thể hủy
     * cả phiếu đã APPROVED / REJECTED / FULFILLED (FE có ẩn nút nhưng đó không
     * phải là ràng buộc nghiệp vụ).
     */
    @Transactional
    public void recallRequest(Long id) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy resource request", HttpStatus.NOT_FOUND));
        if (!"PENDING".equalsIgnoreCase(hr.getStatus())) {
            throw new AppException(
                    "Chỉ thu hồi được yêu cầu đang ở trạng thái chờ duyệt (PENDING).",
                    HttpStatus.CONFLICT);
        }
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
