package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.skill.CreateEvaluationScheduleRequest;
import com.g105.prms_backend.model.dto.skill.EvaluationScheduleDto;
import com.g105.prms_backend.model.dto.skill.RespondScheduleRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.dto.skill.TlEvaluationRequest;
import com.g105.prms_backend.model.entity.EvaluationSchedule;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.EvaluationScheduleRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

import lombok.RequiredArgsConstructor;


@Service
@RequiredArgsConstructor
public class EvaluationScheduleService {

    private final EvaluationScheduleRepository scheduleRepo;
    private final SkillUpdateRequestRepository requestRepo;
    private final StaffMemberRepository staffRepo;
    private final SkillsetRepository skillsetRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillRequestService skillRequestService;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    /**
     * Số lần Staff được phép từ chối lịch đánh giá cho CÙNG một yêu cầu kỹ năng.
     * Chạm ngưỡng thì yêu cầu tự chuyển CANCELLED — không để TL và Staff đẩy qua
     * đẩy lại vô hạn (trước đây mỗi lần DECLINE đều trả yêu cầu về PENDING).
     */
    private static final int MAX_DECLINES_PER_REQUEST = 5;

    private EvaluationScheduleDto toDto(EvaluationSchedule s) {
        return EvaluationScheduleDto.builder()
                .id(s.getScheduleId())
                .skillRequestId(s.getSkillRequest() != null
                        ? s.getSkillRequest().getSkillRequestId() : null)
                .skillName(s.getSkillRequest() != null
                        ? s.getSkillRequest().getSkillset().getName() : null)
                .staffId(s.getStaff().getStaffId())
                .staffName(s.getStaff().getFullName())
                .teamLeadId(s.getTeamLead().getStaffId())
                .teamLeadName(s.getTeamLead().getFullName())
                .proposedTime(s.getProposedTime())
                .scope(s.getScope())
                .status(s.getStatus())
                .declineReason(s.getDeclineReason())
                .respondedAt(s.getRespondedAt())
                .createdAt(s.getCreatedAt())
                .build();
    }

    private boolean leadsTeamOf(StaffMember tl, StaffMember staff) {
        return staff.getTeam() != null
                && staff.getTeam().getTeamLead() != null
                && Objects.equals(staff.getTeam().getTeamLead().getStaffId(), tl.getStaffId());
    }

    private EvaluationSchedule getActive(Long id) {
        return scheduleRepo.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy lịch đánh giá",
                        HttpStatus.NOT_FOUND));
    }

    /** UC-15 — TL proposes an evaluation schedule (status PENDING). */
    @Transactional
    public EvaluationScheduleDto create(CreateEvaluationScheduleRequest req) {
        StaffMember tl = currentUser.getStaff();
        StaffMember staff = staffRepo.findById(req.getStaffId())
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        // Request field rule: staff must be on the sending Teamlead's team
        if (!leadsTeamOf(tl, staff)) {
            throw new AppException("Nhân viên này không thuộc team bạn phụ trách",
                    HttpStatus.FORBIDDEN);
        }
        // BR-01 / AF-01: proposed date/time must be in the future
        if (!req.getProposedTime().isAfter(OffsetDateTime.now())) {
            throw new AppException("Thời điểm đánh giá phải nằm trong tương lai.", HttpStatus.BAD_REQUEST);
        }
        // BR-02 / AF-02: at most one PENDING schedule per staff member
        if (scheduleRepo.existsPendingForStaff(staff.getStaffId())) {
            throw new AppException("Nhân viên này đang có một lịch đánh giá chờ phản hồi.",
                    HttpStatus.CONFLICT);
        }

        SkillUpdateRequest linked = null;
        if (req.getSkillRequestId() != null) {
            linked = skillRequestService.getActive(req.getSkillRequestId());
            if (!Objects.equals(linked.getStaff().getStaffId(), staff.getStaffId())) {
                throw new AppException("Yêu cầu kỹ năng không thuộc về nhân viên được chọn",
                        HttpStatus.BAD_REQUEST);
            }
            if (HrStatus.is(linked.getStatus(), HrStatus.SKILL_REQ_CANCELLED)) {
                throw new AppException("Yêu cầu này đã bị huỷ (nhân viên từ chối lịch quá "
                        + MAX_DECLINES_PER_REQUEST + " lần). Nhân viên cần gửi yêu cầu mới.",
                        HttpStatus.CONFLICT);
            }
            if (!HrStatus.is(linked.getStatus(), HrStatus.SKILL_REQ_PENDING)) {
                throw new AppException("Chỉ lập lịch được cho yêu cầu đang chờ (PENDING)",
                        HttpStatus.CONFLICT);
            }
            linked.setStatus(HrStatus.SKILL_REQ_SCHEDULED);
            linked.setUpdatedAt(OffsetDateTime.now());
            requestRepo.save(linked);
        }

        EvaluationSchedule saved = scheduleRepo.save(EvaluationSchedule.builder()
                .skillRequest(linked)
                .staff(staff)
                .teamLead(tl)
                .proposedTime(req.getProposedTime())
                .scope(req.getScope())
                .status(HrStatus.SCHEDULE_PENDING)
                .build());

        audit.log(currentUser.getAccount(), "EvaluationSchedule", saved.getScheduleId(),
                "CREATE", null, "{\"status\":\"PENDING\"}");
        return toDto(saved);
    }

    /** Listing: TL sees schedules they sent; Staff sees schedules addressed to them. */
    public List<EvaluationScheduleDto> list(String scope, String status) {
        Integer myStaffId = currentUser.getStaff().getStaffId();
        List<EvaluationSchedule> base = "TL".equals(scope)
                ? scheduleRepo.findByTeamLead(myStaffId)
                : scheduleRepo.findByStaff(myStaffId);
        return base.stream()
                .filter(s -> status == null || status.isBlank()
                        || s.getStatus().equalsIgnoreCase(status))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /** Staff accepts or declines a PENDING schedule addressed to them. */
    @Transactional
    public EvaluationScheduleDto respond(Long id, RespondScheduleRequest req) {
        StaffMember me = currentUser.getStaff();
        EvaluationSchedule s = getActive(id);

        if (!Objects.equals(s.getStaff().getStaffId(), me.getStaffId())) {
            throw new AppException("Bạn chỉ có thể phản hồi lịch đánh giá gửi cho chính mình",
                    HttpStatus.FORBIDDEN);
        }
        // BR-01 / AF-01: only a PENDING schedule may be accepted/declined
        if (!HrStatus.is(s.getStatus(), HrStatus.SCHEDULE_PENDING)) {
            throw new AppException("Lịch đánh giá này không còn hiệu lực.",
                    HttpStatus.CONFLICT);
        }

        String old = s.getStatus();
        boolean accept = "ACCEPT".equalsIgnoreCase(req.getDecision());
        s.setStatus(accept ? HrStatus.SCHEDULE_ACCEPTED : HrStatus.SCHEDULE_DECLINED);
        if (!accept) {
            s.setDeclineReason(req.getReason());
        }
        s.setRespondedAt(OffsetDateTime.now());
        s.setUpdatedAt(OffsetDateTime.now());
        scheduleRepo.save(s);

        if (!accept && s.getSkillRequest() != null
                && HrStatus.is(s.getSkillRequest().getStatus(), HrStatus.SKILL_REQ_SCHEDULED)) {
            SkillUpdateRequest linked = s.getSkillRequest();
            // Đếm SAU khi đã lưu lịch vừa DECLINED ở trên nên lần từ chối này được tính.
            long declines = scheduleRepo.findAll().stream()
                    .filter(sc -> !sc.isDeleted()
                            && sc.getSkillRequest() != null
                            && Objects.equals(sc.getSkillRequest().getSkillRequestId(),
                                    linked.getSkillRequestId())
                            && HrStatus.is(sc.getStatus(), HrStatus.SCHEDULE_DECLINED))
                    .count();

            if (declines >= MAX_DECLINES_PER_REQUEST) {
                // Quá ngưỡng: đóng hẳn yêu cầu thay vì trả về hàng đợi cho TL lập lịch lại.
                linked.setStatus(HrStatus.SKILL_REQ_CANCELLED);
                audit.log(currentUser.getAccount(), "SkillUpdateRequest",
                        linked.getSkillRequestId(), "AUTO_CANCEL",
                        "{\"declines\":" + declines + "}",
                        "{\"status\":\"" + HrStatus.SKILL_REQ_CANCELLED + "\"}");
            } else {
                linked.setStatus(HrStatus.SKILL_REQ_PENDING);
            }
            linked.setUpdatedAt(OffsetDateTime.now());
            requestRepo.save(linked);
        }

        audit.log(currentUser.getAccount(), "EvaluationSchedule", id, "RESPOND",
                "{\"status\":\"" + old + "\"}", "{\"status\":\"" + s.getStatus() + "\"}");
        return toDto(s);
    }

    /** TL withdraws a schedule that is still PENDING. */
    @Transactional
    public EvaluationScheduleDto withdraw(Long id) {
        StaffMember tl = currentUser.getStaff();
        EvaluationSchedule s = getActive(id);

        if (!Objects.equals(s.getTeamLead().getStaffId(), tl.getStaffId())) {
            throw new AppException("Bạn chỉ có thể thu hồi lịch do chính mình gửi",
                    HttpStatus.FORBIDDEN);
        }
        if (!HrStatus.is(s.getStatus(), HrStatus.SCHEDULE_PENDING)) {
            throw new AppException("Chỉ thu hồi được lịch đang chờ phản hồi", HttpStatus.CONFLICT);
        }

        String old = s.getStatus();
        s.setStatus(HrStatus.SCHEDULE_CANCELLED);
        s.setUpdatedAt(OffsetDateTime.now());
        scheduleRepo.save(s);

        if (s.getSkillRequest() != null
                && HrStatus.is(s.getSkillRequest().getStatus(), HrStatus.SKILL_REQ_SCHEDULED)) {
            s.getSkillRequest().setStatus(HrStatus.SKILL_REQ_PENDING);
            s.getSkillRequest().setUpdatedAt(OffsetDateTime.now());
            requestRepo.save(s.getSkillRequest());
        }

        audit.log(currentUser.getAccount(), "EvaluationSchedule", id, "WITHDRAW",
                "{\"status\":\"" + old + "\"}", "{\"status\":\"" + s.getStatus() + "\"}");
        return toDto(s);
    }

    @Transactional
    public SkillRequestDto recordResult(Long scheduleId, TlEvaluationRequest req) {
        StaffMember tl = currentUser.getStaff();
        EvaluationSchedule s = getActive(scheduleId);

        if (!Objects.equals(s.getTeamLead().getStaffId(), tl.getStaffId())) {
            throw new AppException("Bạn chỉ có thể ghi kết quả cho lịch do chính mình gửi",
                    HttpStatus.FORBIDDEN);
        }
        //the staff member must have accepted the schedule
        if (!HrStatus.is(s.getStatus(), HrStatus.SCHEDULE_ACCEPTED)) {
            throw new AppException("Nhân viên chưa xác nhận lịch đánh giá này.",
                    HttpStatus.CONFLICT);
        }

        JobLevel assessedLevel = jobLevelRepo.findById(req.getAssessedLevelId())
                .filter(JobLevel::isActive)
                .orElseThrow(() -> new AppException("Level đánh giá không tồn tại hoặc không còn hoạt động",
                        HttpStatus.BAD_REQUEST));

        SkillUpdateRequest r = s.getSkillRequest();
        if (r == null) {
            // Direct-selection schedule: create the request record the result hangs on
            if (req.getSkillsetId() == null) {
                throw new AppException("Chọn kỹ năng được đánh giá trước khi gửi kết quả",
                        HttpStatus.BAD_REQUEST);
            }
            Skillset skill = skillsetRepo.findById(req.getSkillsetId())
                    .filter(Skillset::isActive)
                    .orElseThrow(() -> new AppException("Kỹ năng không tồn tại hoặc không còn hoạt động",
                            HttpStatus.BAD_REQUEST));
            r = SkillUpdateRequest.builder()
                    .staff(s.getStaff())
                    .skillset(skill)
                    .justification("Đánh giá kỹ năng do Teamlead khởi tạo (UC-15)")
                    .status(HrStatus.SKILL_REQ_SCHEDULED)
                    .build();
            s.setSkillRequest(r);
        }

        // one result per schedule — assessedAt != null nghĩa là đã ghi kết quả (REVIEWED cũ).
        // Không dùng status vì SCHEDULED và REVIEWED nay cùng lưu TESTING (chk_sur_status).
        if (r.getAssessedAt() != null) {
            throw new AppException("Kết quả đánh giá đã được gửi cho lịch này", HttpStatus.CONFLICT);
        }

        r.setAssessedLevel(assessedLevel);
        r.setTlComment(req.getComments());
        r.setRecommendation(req.getRecommendation());
        r.setAssessedBy(tl);
        r.setAssessedAt(OffsetDateTime.now());
        r.setStatus(HrStatus.SKILL_REQ_REVIEWED);
        r.setUpdatedAt(OffsetDateTime.now());
        r = requestRepo.save(r);

        s.setSkillRequest(r);
        s.setStatus(HrStatus.SCHEDULE_COMPLETED);
        s.setUpdatedAt(OffsetDateTime.now());
        scheduleRepo.save(s);

        audit.log(currentUser.getAccount(), "SkillUpdateRequest", r.getSkillRequestId(),
                "TL_EVALUATION", null,
                "{\"recommendation\":\"" + req.getRecommendation() + "\"}");
        return skillRequestService.toDto(r);
    }
}