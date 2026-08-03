package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.dto.requirement.HiringDecisionRequest;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.dto.requirement.HrStatusUpdateRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.SkillSet;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.SkillsetRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResourceRequirementService {

    private final HiringRequestRepository hiringRequestRepo;
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    private final CurrentUserService currentUser;
    private final AuditService auditService;

    private void audit(String action, Long hiringRequestId, String oldValue, String newValue) {
        auditService.log(currentUser.getAccount(), "HiringRequest", hiringRequestId,
                action, oldValue, newValue);
    }

    public List<HiringRequest> getRequirements(String status) {
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            return hiringRequestRepo.findByStatusIgnoreCaseOrderByCreatedAtDesc(status);
        }
        return hiringRequestRepo.findAllByOrderByCreatedAtDesc();
    }

    /** UC-49 — RM submits a hiring request (status PENDING). */
    @Transactional
    public HiringRequest createRequirement(CreateResourceRequirementRequest req) {
        var jobPosition = jobPositionRepo.findById(req.getJobPositionId())
                .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc",
                        HttpStatus.NOT_FOUND));

        // UC-49 BR-01: at least one required SkillSet, matched by name against the
        // active dictionary (FE sends skillName/level/quantity — contract preserved).
        var activeSkills = skillsetRepo.findByActiveTrueOrderByName();
        Set<SkillSet> skills = new HashSet<>();
        for (var s : req.getSkills()) {
            skills.add(activeSkills.stream()
                    .filter(k -> k.getName().equalsIgnoreCase(s.getSkillName().trim()))
                    .findFirst()
                    .orElseThrow(() -> new AppException(
                            "Kỹ năng không tồn tại trong từ điển: " + s.getSkillName(),
                            HttpStatus.NOT_FOUND)));
        }

        // UC-49 AF-02: warn on duplicate PENDING request for the same position
        var rm = currentUser.getStaff();
        if (!req.isConfirmDuplicate()
                && hiringRequestRepo.existsPendingForRmAndPosition(rm.getStaffId(),
                        jobPosition.getJobPositionId())) {
            throw new AppException(
                    "Bạn đã có một yêu cầu tuyển dụng đang chờ cho vị trí này. "
                            + "Gửi lại với confirmDuplicate=true để tạo yêu cầu trùng lặp có chủ đích.",
                    HttpStatus.CONFLICT);
        }

        String reason = foldReason(req);

        JobLevel jobLevel = null;
        if (req.getJobLevelId() != null) {
            jobLevel = jobLevelRepo.findById(req.getJobLevelId())
                    .orElseThrow(() -> new AppException("Không tìm thấy level", HttpStatus.NOT_FOUND));
        }

        HiringRequest hr = HiringRequest.builder()
                .requestedByRm(rm)
                .jobPosition(jobPosition)
                .jobLevel(jobLevel)
                .quantity(req.getHeadcount())
                .reason(reason)
                .status("PENDING")
                .requiredSkills(skills)
                .build();

        HiringRequest saved = hiringRequestRepo.save(hr);
        audit("CREATE", saved.getHiringRequestId(), null, "{\"status\":\"PENDING\"}");
        return saved;
    }

    /**
     * UC-49 — RM sửa lại yêu cầu tuyển dụng của mình khi Director chưa quyết
     * (PENDING). Dùng lại chính body của create; bỏ qua chốt trùng vị trí vì đang
     * sửa chính phiếu đó.
     */
    @Transactional
    public HiringRequest updateRequirement(Long id, CreateResourceRequirementRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu tuyển dụng",
                        HttpStatus.NOT_FOUND));
        if (!"PENDING".equalsIgnoreCase(hr.getStatus() == null ? "" : hr.getStatus())) {
            throw new AppException("Chỉ sửa được yêu cầu đang chờ Director duyệt (PENDING)",
                    HttpStatus.CONFLICT);
        }
        var rm = currentUser.getStaff();
        if (hr.getRequestedByRm() == null
                || !hr.getRequestedByRm().getStaffId().equals(rm.getStaffId())) {
            throw new AppException("Bạn chỉ sửa được yêu cầu do chính mình tạo",
                    HttpStatus.FORBIDDEN);
        }

        var jobPosition = jobPositionRepo.findById(req.getJobPositionId())
                .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc",
                        HttpStatus.NOT_FOUND));

        // UC-49 BR-01: vẫn phải có ít nhất 1 kỹ năng và kỹ năng phải có trong từ điển.
        var activeSkills = skillsetRepo.findByActiveTrueOrderByName();
        Set<SkillSet> skills = new HashSet<>();
        for (var s : req.getSkills()) {
            skills.add(activeSkills.stream()
                    .filter(k -> k.getName().equalsIgnoreCase(s.getSkillName().trim()))
                    .findFirst()
                    .orElseThrow(() -> new AppException(
                            "Kỹ năng không tồn tại trong từ điển: " + s.getSkillName(),
                            HttpStatus.NOT_FOUND)));
        }

        JobLevel jobLevel = null;
        if (req.getJobLevelId() != null) {
            jobLevel = jobLevelRepo.findById(req.getJobLevelId())
                    .orElseThrow(() -> new AppException("Không tìm thấy level", HttpStatus.NOT_FOUND));
        }

        hr.setJobPosition(jobPosition);
        hr.setJobLevel(jobLevel);
        hr.setQuantity(req.getHeadcount());
        hr.setReason(foldReason(req));
        hr.setUpdatedAt(OffsetDateTime.now());
        HiringRequest saved = hiringRequestRepo.save(hr);

        audit("UPDATE", id, null, "{\"quantity\":" + req.getHeadcount() + "}");
        return saved;
    }

    @Transactional
    public void submitRequirement(Long id) {
        // hiring_request has no DRAFT stage; creation already sets PENDING, so this
        // is a no-op kept only to preserve the existing API surface.
        if (!hiringRequestRepo.existsById(id)) {
            throw new AppException("Không tìm thấy bản ghi yêu cầu tuyển dụng", HttpStatus.NOT_FOUND);
        }
    }

    @Transactional
    public void recallRequirement(Long id) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy bản ghi yêu cầu tuyển dụng",
                        HttpStatus.NOT_FOUND));
        hr.setStatus("CANCELLED");
        hiringRequestRepo.save(hr);
    }

    /**
     * Fold title/priority/neededBy/project vào `reason` — hiring_request không có cột
     * riêng cho những trường này. Dùng chung create/update để 2 luồng cùng format.
     */
    private String foldReason(CreateResourceRequirementRequest req) {
        return String.format(
                "%s%nƯu tiên: %s%nCần trước: %s%nDự án: %s%nLý do: %s",
                req.getTitle() != null ? req.getTitle() : "",
                req.getPriority() != null ? req.getPriority().toUpperCase() : "MEDIUM",
                req.getNeededBy() != null ? req.getNeededBy().toString() : "N/A",
                req.getProjectId() != null ? "#" + req.getProjectId() : "N/A",
                req.getJustification());
    }

    public HiringRequestDto toDto(HiringRequest hr) {
        return HiringRequestDto.builder()
                .id(hr.getHiringRequestId())
                .jobPositionName(hr.getJobPosition() != null ? hr.getJobPosition().getName() : null)
                .jobLevelName(hr.getJobLevel() != null ? hr.getJobLevel().getName() : null)
                .requiredSkillNames(hr.getRequiredSkills() != null
                        ? hr.getRequiredSkills().stream().map(SkillSet::getName)
                                .collect(Collectors.toList())
                        : List.of())
                .quantity(hr.getQuantity())
                .reason(hr.getReason())
                .status(hr.getStatus())
                .requestedByName(hr.getRequestedByRm() != null
                        ? hr.getRequestedByRm().getFullName() : null)
                .approvedByDirectorName(hr.getApprovedByDirector() != null
                        ? hr.getApprovedByDirector().getFullName() : null)
                .decisionReason(hr.getDecisionReason())
                .decidedAt(hr.getDecidedAt())
                .createdAt(hr.getCreatedAt())
                .build();
    }

    /** Kept for DirectorDashboardService and HR/Director listing (all records). */
    public List<HiringRequestDto> listDto() {
        return hiringRequestRepo.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toDto).collect(Collectors.toList());
    }

    /**
     * UC-51 BR-01 — role-scoped listing with optional status filter:
     * RM sees only their own submissions; HR and Director see all.
     */
    public List<HiringRequestDto> listFor(boolean rmScope, String status) {
        List<HiringRequest> base = rmScope
                ? hiringRequestRepo.findByRequestedByRm_StaffIdOrderByCreatedAtDesc(
                        currentUser.getStaff().getStaffId())
                : hiringRequestRepo.findAllByOrderByCreatedAtDesc();
        return base.stream()
                .filter(h -> status == null || status.isBlank()
                        || h.getStatus() != null && h.getStatus().equalsIgnoreCase(status))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /** UC-50 — Director approves/rejects; only PENDING may be decided (BR-01). */
    @Transactional
    public HiringRequestDto decide(Long id, HiringDecisionRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu tuyển dụng",
                        HttpStatus.NOT_FOUND));
        if (!"PENDING".equalsIgnoreCase(hr.getStatus())) {
            throw new AppException("Yêu cầu này đã được quyết định trước đó.", HttpStatus.CONFLICT);
        }
        String oldStatus = hr.getStatus();
        hr.setStatus(req.getDecision());
        hr.setDecisionReason(req.getReason());
        hr.setDecidedAt(OffsetDateTime.now());
        hr.setApprovedByDirector(currentUser.getStaff());
        hr.setUpdatedAt(OffsetDateTime.now());
        HiringRequestDto dto = toDto(hiringRequestRepo.save(hr));
        audit("DIRECTOR_DECISION", id, "{\"status\":\"" + oldStatus + "\"}",
                "{\"status\":\"" + req.getDecision()
                        + (req.getReason() != null ? " — " + req.getReason().replace("\"", "'") : "")
                        + "\"}");
        return dto;
    }

    /** FT-17 / SCR-25 — HR updates recruitment progress after approval. */
    @Transactional
    public HiringRequestDto updateHrStatus(Long id, HrStatusUpdateRequest req) {
        HiringRequest hr = hiringRequestRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu tuyển dụng",
                        HttpStatus.NOT_FOUND));
        // chk_hrq_status KHÔNG có INPROGRESS → bỏ hẳn: chỉ APPROVED mới cập nhật được,
        // và chỉ đặt được FULFILLED (đã tuyển đủ). Các trạng thái khác dùng luồng riêng
        // (Director APPROVED/REJECTED, RM recall → CANCELLED).
        if (!"APPROVED".equalsIgnoreCase(hr.getStatus() == null ? "" : hr.getStatus())) {
            throw new AppException(
                    "Chỉ cập nhật được khi yêu cầu đã được Director duyệt (APPROVED)",
                    HttpStatus.CONFLICT);
        }
        String target = req.getStatus() == null ? "" : req.getStatus().trim().toUpperCase();
        if (!"FULFILLED".equals(target)) {
            throw new AppException(
                    "Chỉ có thể đánh dấu FULFILLED (đã tuyển đủ) sau khi Director duyệt",
                    HttpStatus.BAD_REQUEST);
        }
        String oldStatus = hr.getStatus();
        hr.setStatus("FULFILLED");
        hr.setUpdatedAt(OffsetDateTime.now());
        HiringRequestDto dto = toDto(hiringRequestRepo.save(hr));
        audit("HR_STATUS_UPDATE", id, "{\"status\":\"" + oldStatus + "\"}",
                "{\"status\":\"" + req.getStatus() + "\"}");
        return dto;
    }
}