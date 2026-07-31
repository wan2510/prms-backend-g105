package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.skill.CreateSkillRequestRequest;
import com.g105.prms_backend.model.dto.skill.HrSkillDecisionRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SkillRequestService {

    private final SkillUpdateRequestRepository requestRepo;
    private final SkillsetRepository skillsetRepo;
    private final JobLevelRepository jobLevelRepo;
    private final StaffMemberRepository staffRepo;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    SkillRequestDto toDto(SkillUpdateRequest r) {
        return SkillRequestDto.builder()
                .id(r.getSkillRequestId())
                .staffId(r.getStaff().getStaffId())
                .staffName(r.getStaff().getFullName())
                .teamName(r.getStaff().getTeam() != null ? r.getStaff().getTeam().getTeamName() : null)
                .skillsetId(r.getSkillset().getSkillsetId())
                .skillName(r.getSkillset().getName())
                .currentLevelName(r.getStaff().getJobLevel() != null
                        ? r.getStaff().getJobLevel().getName() : null)
                .requestedLevelId(r.getRequestedLevel() != null
                        ? r.getRequestedLevel().getJobLevelId() : null)
                .requestedLevelName(r.getRequestedLevel() != null
                        ? r.getRequestedLevel().getName() : null)
                .justification(r.getJustification())
                .evidence(r.getEvidence())
                .status(r.getStatus())
                .assessedLevelName(r.getAssessedLevel() != null
                        ? r.getAssessedLevel().getName() : null)
                .tlComment(r.getTlComment())
                .recommendation(r.getRecommendation())
                .assessedByName(r.getAssessedBy() != null ? r.getAssessedBy().getFullName() : null)
                .assessedAt(r.getAssessedAt())
                .hrComment(r.getHrComment())
                .decidedByName(r.getDecidedBy() != null ? r.getDecidedBy().getFullName() : null)
                .decidedAt(r.getDecidedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    /** Staff submits a skill update request (status PENDING). */
    @Transactional
    public SkillRequestDto create(CreateSkillRequestRequest req) {
        StaffMember me = currentUser.getStaff();

        Skillset skill = skillsetRepo.findById(req.getSkillsetId())
                .orElseThrow(() -> new AppException("Không tìm thấy kỹ năng", HttpStatus.NOT_FOUND));
        if (!skill.isActive()) {
            throw new AppException("Kỹ năng này không còn hoạt động trong từ điển",
                    HttpStatus.BAD_REQUEST);
        }

        // target_level_id là NOT NULL trong DB → level mong muốn BẮT BUỘC (UC-05).
        // @NotNull ở DTO đã chặn ở tầng validation (trả 400); check này là phòng thủ tầng service.
        if (req.getRequestedLevelId() == null) {
            throw new AppException("Level mong muốn là bắt buộc", HttpStatus.BAD_REQUEST);
        }
        JobLevel requestedLevel = jobLevelRepo.findById(req.getRequestedLevelId())
                .filter(JobLevel::isActive)
                .orElseThrow(() -> new AppException("Level mong muốn không tồn tại hoặc không còn hoạt động",
                        HttpStatus.BAD_REQUEST));

        // at most one open request per skill
        if (requestRepo.existsOpenForStaffAndSkill(me.getStaffId(), skill.getSkillsetId())) {
            throw new AppException("Bạn đã có một yêu cầu đang chờ xử lý cho kỹ năng này.",
                    HttpStatus.CONFLICT);
        }

        SkillUpdateRequest saved = requestRepo.save(SkillUpdateRequest.builder()
                .staff(me)
                .skillset(skill)
                .requestedLevel(requestedLevel)
                .justification(req.getJustification())
                .evidence(req.getEvidence())
                .status(HrStatus.SKILL_REQ_PENDING)
                .build());

        audit.log(currentUser.getAccount(), "SkillUpdateRequest", saved.getSkillRequestId(),
                "CREATE", null, "{\"status\":\"PENDING\"}");
        return toDto(saved);
    }

    /**
     * Staff sửa lại yêu cầu của CHÍNH MÌNH khi còn PENDING (chưa ai lên lịch đánh
     * giá, chưa ai quyết định). Sau khi TL đã lập lịch (TESTING) hoặc HR đã quyết
     * (PASSED/NOT_PASSED) thì khoá — sửa lúc đó sẽ làm sai lệch cái đã được đánh giá.
     */
    @Transactional
    public SkillRequestDto update(Long id, CreateSkillRequestRequest req) {
        StaffMember me = currentUser.getStaff();
        SkillUpdateRequest r = getActive(id);

        requireOwner(r, me, "sửa");
        if (!HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_PENDING)) {
            throw new AppException(
                    "Chỉ sửa được yêu cầu đang chờ lên lịch đánh giá (PENDING)",
                    HttpStatus.CONFLICT);
        }

        Skillset skill = skillsetRepo.findById(req.getSkillsetId())
                .orElseThrow(() -> new AppException("Không tìm thấy kỹ năng", HttpStatus.NOT_FOUND));
        if (!skill.isActive()) {
            throw new AppException("Kỹ năng này không còn hoạt động trong từ điển",
                    HttpStatus.BAD_REQUEST);
        }
        if (req.getRequestedLevelId() == null) {
            throw new AppException("Level mong muốn là bắt buộc", HttpStatus.BAD_REQUEST);
        }
        JobLevel requestedLevel = jobLevelRepo.findById(req.getRequestedLevelId())
                .filter(JobLevel::isActive)
                .orElseThrow(() -> new AppException("Level mong muốn không tồn tại hoặc không còn hoạt động",
                        HttpStatus.BAD_REQUEST));

        // Đổi sang kỹ năng khác thì phải giữ nguyên rule "1 yêu cầu mở / 1 kỹ năng"
        // của create(); đổi về chính kỹ năng cũ thì không tính là trùng.
        if (!skill.getSkillsetId().equals(r.getSkillset().getSkillsetId())
                && requestRepo.existsOpenForStaffAndSkill(me.getStaffId(), skill.getSkillsetId())) {
            throw new AppException("Bạn đã có một yêu cầu đang chờ xử lý cho kỹ năng này.",
                    HttpStatus.CONFLICT);
        }

        r.setSkillset(skill);
        r.setRequestedLevel(requestedLevel);
        r.setJustification(req.getJustification());
        r.setEvidence(req.getEvidence());
        r.setUpdatedAt(OffsetDateTime.now());
        requestRepo.save(r);

        audit.log(currentUser.getAccount(), "SkillUpdateRequest", id, "UPDATE", null,
                "{\"skillsetId\":" + skill.getSkillsetId() + "}");
        return toDto(r);
    }

    /**
     * Staff tự huỷ yêu cầu của mình khi còn PENDING. Dùng trạng thái CANCELLED vốn
     * đã có sẵn trong DB CHECK chk_sur_status (trước đây chưa nơi nào dùng tới),
     * nên không cần đổi schema.
     */
    @Transactional
    public SkillRequestDto cancel(Long id) {
        StaffMember me = currentUser.getStaff();
        SkillUpdateRequest r = getActive(id);

        requireOwner(r, me, "huỷ");
        if (!HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_PENDING)) {
            throw new AppException(
                    "Chỉ huỷ được yêu cầu đang chờ lên lịch đánh giá (PENDING)",
                    HttpStatus.CONFLICT);
        }

        String old = r.getStatus();
        r.setStatus(HrStatus.SKILL_REQ_CANCELLED);
        r.setUpdatedAt(OffsetDateTime.now());
        requestRepo.save(r);

        audit.log(currentUser.getAccount(), "SkillUpdateRequest", id, "CANCEL", old,
                HrStatus.SKILL_REQ_CANCELLED);
        return toDto(r);
    }

    private void requireOwner(SkillUpdateRequest r, StaffMember me, String action) {
        if (!Objects.equals(r.getStaff().getStaffId(), me.getStaffId())) {
            throw new AppException("Bạn chỉ có thể " + action + " yêu cầu của chính mình",
                    HttpStatus.FORBIDDEN);
        }
    }

    /** role-scoped listing with status & staff filters. */
    public List<SkillRequestDto> list(String scope, String status, Integer staffId) {
        List<SkillUpdateRequest> base = switch (scope) {
            case "HR" -> requestRepo.findAllActive();
            case "TL" -> requestRepo.findByTeamLead(currentUser.getStaff().getStaffId());
            default -> requestRepo.findByStaff(currentUser.getStaff().getStaffId());
        };
        return base.stream()
                .filter(r -> status == null || status.isBlank()
                        || r.getStatus().equalsIgnoreCase(status))
                .filter(r -> staffId == null || Objects.equals(r.getStaff().getStaffId(), staffId))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public SkillRequestDto detail(Long id) {
        return toDto(getActive(id));
    }

    SkillUpdateRequest getActive(Long id) {
        return requestRepo.findById(id)
                .filter(r -> !r.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu cập nhật kỹ năng",
                        HttpStatus.NOT_FOUND));
    }

    @Transactional
    public SkillRequestDto decide(Long id, HrSkillDecisionRequest req) {
        SkillUpdateRequest r = getActive(id);

        // PENDING = HR quyết trực tiếp; hoặc TESTING đã có kết quả đánh giá (assessedAt != null,
        // tương ứng trạng thái REVIEWED cũ). TESTING mà chưa có kết quả (mới lên lịch) chưa quyết được.
        boolean decidable = HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_PENDING)
                || (HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_REVIEWED) && r.getAssessedAt() != null);
        if (!decidable) {
            throw new AppException(
                    "Chỉ quyết định được yêu cầu đang chờ (PENDING) hoặc đã có kết quả đánh giá",
                    HttpStatus.CONFLICT);
        }

        String old = r.getStatus();
        boolean approve = "APPROVE".equalsIgnoreCase(req.getDecision());

        if (approve) {
            // target skill must still be an active dictionary entry
            if (!r.getSkillset().isActive()) {
                throw new AppException(
                        "Kỹ năng này chưa có trong từ điển — hãy khai báo ở mục Quản lý kỹ năng trước.",
                        HttpStatus.BAD_REQUEST);
            }

            StaffMember staff = staffRepo.findById(r.getStaff().getStaffId())
                    .orElseThrow(() -> new AppException("Không tìm thấy nhân viên",
                            HttpStatus.NOT_FOUND));
            staff.getSkills().add(r.getSkillset());

            JobLevel newLevel = resolveLevelToApply(req, r);
            if (newLevel != null) {
                staff.setJobLevel(newLevel);
            }
            staff.setUpdatedAt(OffsetDateTime.now());
            staffRepo.save(staff);

            r.setStatus(HrStatus.SKILL_REQ_COMPLETED);
        } else {
            r.setStatus(HrStatus.SKILL_REQ_REJECTED);
        }

        r.setHrComment(req.getHrComment());
        r.setDecidedBy(currentUser.getStaff());
        r.setDecidedAt(OffsetDateTime.now());
        r.setUpdatedAt(OffsetDateTime.now());
        requestRepo.save(r);

        audit.log(currentUser.getAccount(), "SkillUpdateRequest", id,
                "HR_DECISION", old, r.getStatus());
        return toDto(r);
    }

    private JobLevel resolveLevelToApply(HrSkillDecisionRequest req, SkillUpdateRequest r) {
        Integer levelId = req.getNewLevelId();
        if (levelId != null) {
            return jobLevelRepo.findById(levelId)
                    .filter(JobLevel::isActive)
                    .orElseThrow(() -> new AppException(
                            "Level được chọn không tồn tại hoặc không còn hoạt động",
                            HttpStatus.BAD_REQUEST));
        }
        if (r.getAssessedLevel() != null && "UPGRADE".equalsIgnoreCase(r.getRecommendation())) {
            return r.getAssessedLevel();
        }
        return null;
    }
}
