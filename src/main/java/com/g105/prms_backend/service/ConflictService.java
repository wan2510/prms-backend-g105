package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.conflict.AllocationAnalysisDto;
import com.g105.prms_backend.model.dto.conflict.CastVoteRequest;
import com.g105.prms_backend.model.dto.conflict.CloseConflictRequest;
import com.g105.prms_backend.model.dto.conflict.ConfirmFinalDecisionRequest;
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.DashboardStatsDto;
import com.g105.prms_backend.model.dto.conflict.PendingReportDto;
import com.g105.prms_backend.model.dto.conflict.ProposalDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.RaiseConflictFlagRequest;
import com.g105.prms_backend.model.dto.conflict.ResourcePoolDto;
import com.g105.prms_backend.model.dto.conflict.RespondProposalRequest;
import com.g105.prms_backend.model.dto.effort.StaffAllocationCalendarDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.ResolutionProposal;
import com.g105.prms_backend.model.entity.ResolveWay;
import com.g105.prms_backend.model.entity.SkillSet;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Vote;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.ReportRepository;
import com.g105.prms_backend.repository.ResolutionProposalRepository;
import com.g105.prms_backend.repository.ResolveWayRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.repository.VoteRepository;

import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class ConflictService {

    private final ConflictCaseRepository conflictRepo;
    private final ResolutionProposalRepository proposalRepo;
    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;
    private final ReportRepository reportRepo;
    private final HiringRequestRepository hiringRequestRepo;
    private final VoteRepository voteRepo;                 // SCR-36
    private final ResolveWayRepository resolveWayRepo;     // SCR-36
    private final EscalationCaseRepository escalationRepo; // đưa vụ việc về RM sau khi Director quyết
    private final EffortCalculationService effortCalc;     // nguồn duy nhất của mọi con số tải
    private final AllocationRequestRepository allocReqRepo; // prefill Hiring Request từ đơn phân bổ
    private final WorkingDayService workingDay;             // quy đổi %phân bổ ↔ số giờ kế hoạch

    private static final Set<String> VALID_CONFLICT_TYPES = Set.of(
        "OVER_ALLOCATION", "SCHEDULE_OVERLAP", "SKILL_MISMATCH", "LEAVE_CONFLICT", "OTHER");

    private Account currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
    }

    private Staff currentStaff() {
        return currentAccount().getStaff();
    }

    private String currentRole() {
        return SecurityContextHolder.getContext().getAuthentication()
            .getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
    }

    private List<String> involvedProjects(Integer staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName())
            .distinct().collect(Collectors.toList());
    }

    private void audit(String action, Conflict c, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
            .actorAccount(currentAccount())
            .entityType("ConflictCase")
            .entityId(String.valueOf(c.getConflictCaseId()))
            .action(action)
            .oldValue(oldValue)
            .newValue(newValue)
            .build());
    }

    private ProposalDto toProposalDto(ResolutionProposal p) {
        // SCR-36 — tally vote trên phương án + vote của user hiện tại
        List<Vote> votes = voteRepo.findByProposal_ProposalId(p.getProposalId());
        // DB chk_vote_decision lưu AGREE/DISAGREE/ABSTAIN; UI (SCR-36) dùng APPROVE/REJECT.
        int approve = (int) votes.stream().filter(v -> "APPROVE".equals(toUiDecision(v.getDecision()))).count();
        int reject = (int) votes.stream().filter(v -> "REJECT".equals(toUiDecision(v.getDecision()))).count();
        Integer meId = currentStaffOrNull();
        String myVote = meId == null ? null : votes.stream()
            .filter(v -> v.getVoterStaff() != null && meId.equals(v.getVoterStaff().getStaffId()))
            .map(v -> toUiDecision(v.getDecision())).findFirst().orElse(null);
        return ProposalDto.builder()
            .proposalId(p.getProposalId())
            .optionType(p.getOptionType())
            .description(p.getDescription())
            .proposedByName(p.getProposedBy().getFullName())
            .responseStatus(p.getResponseStatus())
            .respondedByName(p.getRespondedBy() != null ? p.getRespondedBy().getFullName() : null)
            .respondedAt(p.getRespondedAt())
            .createdAt(p.getCreatedAt())
            .approveCount(approve)
            .rejectCount(reject)
            .voteCount(votes.size())
            .myVote(myVote)
            .build();
    }

    private Integer currentStaffOrNull() {
        try {
            Staff s = currentStaff();
            return s != null ? s.getStaffId() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Id các phương án mà một người có role DIRECTOR đã bỏ phiếu TÁN THÀNH (APPROVE)
     * trong vụ việc. Dùng để mọi role (RM/PM/TL/HR) thấy được "Giám đốc đã chọn" NGAY
     * khi Director vote — chưa cần Director "Ban hành phán quyết ràng buộc" (Final
     * Decision). Role của người bỏ phiếu tra qua tài khoản gắn với staff đó
     * (Account.role.code == "DIRECTOR").
     */
    public List<Long> directorApprovedProposalIds(Long conflictCaseId) {
        return voteRepo.findByConflictCase_ConflictCaseIdOrderByVotedAtAsc(conflictCaseId).stream()
            .filter(v -> "APPROVE".equals(toUiDecision(v.getDecision())))
            .filter(v -> v.getProposal() != null && v.getVoterStaff() != null)
            .filter(v -> userRepo.findByStaff_StaffIdAndDeletedFalse(v.getVoterStaff().getStaffId())
                .map(a -> a.getRole() != null && "DIRECTOR".equals(a.getRole().getCode()))
                .orElse(false))
            .map(v -> v.getProposal().getProposalId())
            .distinct()
            .collect(Collectors.toList());
    }

    /**
     * Dữ liệu điền sẵn (prefill) cho phiếu Hiring Request khi RM chốt phương án
     * "tuyển nhân sự ngoài": lấy từ đơn allocation request MỚI NHẤT của nhân sự bị
     * xung đột — Dự án, Vị trí, Level, và danh sách Skill yêu cầu. Trả về Map (JSON)
     * để KHÔNG phải thêm DTO mới. Map rỗng nếu nhân sự không gắn đơn nào.
     */
    public Map<String, Object> hiringPrefill(Long caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy vụ việc xung đột", HttpStatus.NOT_FOUND));
        Integer staffId = c.getStaff().getStaffId();
        AllocationRequest req = allocReqRepo.findByRequestedStaff_StaffIdAndDeletedFalse(staffId).stream()
            .max(Comparator.comparing(AllocationRequest::getCreatedAt,
                    Comparator.nullsFirst(Comparator.naturalOrder())))
            .orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("affectedStaffName", c.getStaff().getFullName());
        if (req == null) {
            return out; // khong co don -> form de trong, RM tu nhap
        }
        if (req.getProject() != null) {
            out.put("projectId", req.getProject().getProjectId());
            out.put("projectName", req.getProject().getProjectName());
        }
        if (req.getJobPosition() != null) {
            out.put("jobPositionId", req.getJobPosition().getJobPositionId());
            out.put("jobPositionName", req.getJobPosition().getName());
        }
        if (req.getJobLevel() != null) {
            out.put("jobLevelId", req.getJobLevel().getJobLevelId());
            out.put("jobLevelName", req.getJobLevel().getName());
        }
        List<Integer> skillIds = new ArrayList<>();
        List<String> skillNames = new ArrayList<>();
        if (req.getRequiredSkills() != null) {
            for (SkillSet s : req.getRequiredSkills()) {
                skillIds.add(s.getSkillsetId());
                skillNames.add(s.getName());
            }
        }
        out.put("skillIds", skillIds);
        out.put("skillNames", skillNames);
        return out;
    }

    private ConflictCaseDto toDto(Conflict c) {
        // Đỉnh tải theo ngày trong cửa sổ mặc định, KHÔNG phải tổng dồn mọi phân bổ:
        // hồ sơ vụ việc phải nói người này đang quá tải BÂY GIỜ, chứ không kể lại
        // những phân bổ đã hết hiệu lực từ năm ngoái.
        BigDecimal alloc = effortCalc.forDisplay(
            effortCalc.peakForConflictFromToday(c.getStaff().getStaffId()));
        List<ProposalDto> proposals = proposalRepo
            .findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(c.getConflictCaseId())
            .stream().map(this::toProposalDto).collect(Collectors.toList());
        return ConflictCaseDto.builder()
            .caseId(c.getConflictCaseId())
            .affectedStaffName(c.getStaff().getFullName())
            .affectedStaffId(c.getStaff().getStaffId())
            .conflictType(c.getConflictType())
            .involvedProjects(involvedProjects(c.getStaff().getStaffId()))
            .status(c.getStatus())
            .detectedAt(c.getDetectedAt())
            .rmAnalysis(c.getRmAnalysis())
            .currentAllocationPercent(alloc)
            .proposals(proposals)
            // Final Decision đã chốt (nếu có) + hành động được phép, để FE khoá đúng nút.
            .finalDecisionType(c.getFinalDecisionType())
            .finalDecisionSource(c.getFinalDecisionSource())
            .finalDecisionAction(c.getFinalDecisionType() != null
                ? ResolutionPolicy.allowedAction(c.getFinalDecisionType()).name() : null)
            .finalDecisionByName(c.getFinalDecisionBy() != null ? c.getFinalDecisionBy().getFullName() : null)
            .finalDecisionAt(c.getFinalDecisionAt())
            .build();
    }

    public List<ConflictCaseDto> list(String status) {
        String role = currentRole();
        // Trước khi liệt kê cho các vai trò nhìn toàn trung tâm, quét lại tải theo
        // PHÂN BỔ để những xung đột "sắp diễn ra" (đã phân bổ vượt trần nhưng chưa có
        // task hoặc chưa tới ngày quá tải) hiện ra ngay — kể cả với phân bổ được tạo
        // ngoài luồng acceptCandidate (dữ liệu seed/import).
        if (Set.of("RESOURCE_MANAGER", "DIRECTOR", "HR").contains(role)) {
            // Đưa các vụ đã có quyết định của Director trở lại RM trước, rồi mới quét tải.
            reconcileEscalatedDecisions();
            rescanOverAllocations();
        }
        List<Conflict> cases;
        if ("RESOURCE_MANAGER".equals(role)) {
            cases = status != null && !status.isBlank()
                ? conflictRepo.findByStatusOrderByDetectedAtDesc(status)
                : conflictRepo.findAllByOrderByDetectedAtDesc();
        } else if ("PROJECT_MANAGER".equals(role)) {
            cases = conflictRepo.findByPmStaffId(currentStaff().getStaffId());
        } else if ("TEAM_LEAD".equals(role)) {
            cases = conflictRepo.findByTeamLeadStaffId(currentStaff().getStaffId());
        } else if ("DIRECTOR".equals(role) || "HR".equals(role)) {
            cases = status != null && !status.isBlank()
                ? conflictRepo.findByStatusOrderByDetectedAtDesc(status)
                : conflictRepo.findAllByOrderByDetectedAtDesc();
        } else {
            cases = Collections.emptyList();
        }
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    public ConflictCaseDto detail(Long caseId) {
        return toDto(readableCase(caseId));
    }

    /**
     * Nạp một vụ việc kèm kiểm tra quyền đọc. Tách riêng để mọi endpoint đọc chi
     * tiết (hồ sơ, timeline) dùng chung đúng một luật, tránh việc thêm endpoint
     * mới lại quên chặn PM không liên quan.
     */
    private Conflict readableCase(Long caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy vụ việc xung đột", HttpStatus.NOT_FOUND));
        if ("PROJECT_MANAGER".equals(currentRole())) {
            boolean related = assignmentRepo.findActiveByStaff(c.getStaff().getStaffId())
                .stream().anyMatch(a -> a.getProject() != null && a.getProject().getOwnerPm() != null
                    && a.getProject().getOwnerPm().getStaffId().equals(currentStaff().getStaffId()));
            if (!related) throw new AppException("Bạn không có quyền truy cập nội dung này", HttpStatus.FORBIDDEN);
        }
        return c;
    }

    // ── Timeline cho màn xử lý xung đột ─────────────────────────────────

    /**
     * Dải tải theo thời gian của nhân sự bị ảnh hưởng trong một vụ việc, để màn
     * xử lý xung đột vẽ được các đoạn phân bổ thay vì chỉ hiện một con số tổng.
     *
     * <p>Con số {@code currentAllocationPercent} trong hồ sơ vụ việc là tổng dồn
     * mọi phân bổ đang hiệu lực, nên nó nói "quá tải" mà không nói quá tải ở
     * ĐOẠN NÀO. Timeline trả về từng đoạn thời gian kèm mức chiếm dụng trong
     * đoạn đó, cùng hai danh sách đoạn vi phạm, nhờ vậy người xử lý nhìn ra ngay
     * phải cắt bớt khoảng nào chứ không phải cắt cả phân bổ.
     *
     * @param from để trống thì lấy mặc định (xem {@link #defaultWindowFrom})
     * @param to   để trống thì lấy {@code from} cộng 6 tháng
     */
    public StaffEffortTimelineDto timeline(Long caseId, LocalDate from, LocalDate to) {
        Conflict c = readableCase(caseId);
        LocalDate f = from != null ? from : defaultWindowFrom(c);
        LocalDate t = to != null ? to : f.plusMonths(6);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                HttpStatus.BAD_REQUEST);
        }
        return effortCalc.timelineOf(c.getStaff(), f, t);
    }

    /**
     * Timeline của một nhân sự bất kỳ, không gắn với vụ việc nào — dùng cho bảng
     * chọn ứng viên của Department Lead và kho nguồn lực, nơi cần xem trước tải của
     * người định chọn.
     */
    public StaffEffortTimelineDto staffTimeline(Integer staffId, LocalDate from, LocalDate to) {
        Staff staff = staffRepo.findById(staffId)
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
        LocalDate f = from != null ? from : LocalDate.now().minusMonths(1).withDayOfMonth(1);
        LocalDate t = to != null ? to : f.plusMonths(6);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                HttpStatus.BAD_REQUEST);
        }
        return effortCalc.timelineOf(staff, f, t);
    }

    /**
     * ALLOCATION EFFORT theo NGÀY của nhân sự bị ảnh hưởng — dữ liệu cho màn xử lý
     * xung đột dạng LỊCH (T2–T6, xanh/đỏ). Cùng luật quyền đọc với {@link #timeline}.
     */
    public StaffAllocationCalendarDto allocationCalendar(Long caseId, LocalDate from, LocalDate to) {
        Conflict c = readableCase(caseId);
        LocalDate f = from != null ? from : defaultWindowFrom(c);
        // Lịch conflict mặc định chỉ hiển thị 30 NGÀY (trước đây 6 tháng, quá rộng).
        // HR/RM vẫn đổi khoảng xem bằng bộ chọn ngày trên màn hình nếu cần xa hơn.
        LocalDate t = to != null ? to : f.plusDays(30);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                HttpStatus.BAD_REQUEST);
        }
        return effortCalc.allocationCalendar(c.getStaff(), f, t);
    }

    /** Lịch phân bổ của một nhân sự bất kỳ (không gắn vụ việc) — dùng chung component lịch. */
    public StaffAllocationCalendarDto staffAllocationCalendar(Integer staffId, LocalDate from, LocalDate to) {
        Staff staff = staffRepo.findById(staffId)
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
        LocalDate f = from != null ? from : LocalDate.now().minusMonths(1).withDayOfMonth(1);
        LocalDate t = to != null ? to : f.plusMonths(6);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                HttpStatus.BAD_REQUEST);
        }
        return effortCalc.allocationCalendar(staff, f, t);
    }

    /**
     * Mốc đầu cửa sổ mặc định: đầu tháng của thời điểm sớm hơn giữa "hôm nay" và
     * "lúc phát hiện xung đột". Lấy cả quá khứ vì một vụ việc phát hiện từ tháng
     * trước mà chỉ vẽ từ hôm nay thì đoạn gây ra nó đã nằm ngoài khung hình.
     */
    private LocalDate defaultWindowFrom(Conflict c) {
        LocalDate today = LocalDate.now();
        LocalDate detected = c.getDetectedAt() != null ? c.getDetectedAt().toLocalDate() : today;
        return (detected.isBefore(today) ? detected : today).withDayOfMonth(1);
    }

    @Transactional
    public void analyse(Long caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (!"DETECTED".equals(c.getStatus()))
            throw new AppException("Case chưa ở trạng thái DETECTED", HttpStatus.BAD_REQUEST);
        c.setStatus("ANALYSING");
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);
    }

    /**
     * CASE A — RM CHỐT Final Decision cho luồng thống nhất thường: sau khi các bên đề
     * xuất & bỏ phiếu, RM chọn Resolution Type đã thống nhất. Cả luồng này và luồng
     * Director (EscalationService) đều ghi vào cùng {@code finalDecisionType}, nên phần
     * khoá hành động phía sau dùng CHUNG một logic ({@link ResolutionPolicy}).
     *
     * <p>KHÔNG tự động resolve: Final Decision chỉ là "đã quyết hướng xử lý". Vụ việc
     * chỉ chuyển RESOLVED khi đã thực thi hành động và tải thực tế ≤ ngưỡng (recalc).
     */
    @Transactional
    public ConflictCaseDto confirmFinalDecision(Long caseId, ConfirmFinalDecisionRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy vụ việc xung đột", HttpStatus.NOT_FOUND));
        if (c.getFinalDecisionType() != null)
            throw new AppException("Vụ việc đã chốt Final Decision — không đổi loại phương án được nữa.", HttpStatus.CONFLICT);
        if (Set.of("CLOSED", "RAISING").contains(c.getStatus()))
            throw new AppException("Vụ việc đã đóng hoặc đã trình lên Director — không chốt Final Decision tại đây.", HttpStatus.CONFLICT);

        String type = req.getResolutionType() == null ? null : req.getResolutionType().trim();
        if (type == null || type.isBlank())
            throw new AppException("Cần chọn hoặc nhập loại phương án để chốt Final Decision.", HttpStatus.BAD_REQUEST);

        // Final Decision phải ứng với một phương án ĐÃ ĐƯỢC ĐỀ XUẤT trong vụ việc —
        // KHÔNG bắt buộc là Resolution Type chuẩn: cho phép loại TỰ NHẬP (custom, vd
        // "Tuyển nhân sự ngoài"), miễn là đã có ai đó đề xuất đúng loại đó. Lưu lại
        // ĐÚNG chuỗi option_type của phương án (giữ nguyên hoa/thường) để FE khớp
        // nhãn + nhận diện "loại không chuẩn" ⇒ mở khoá đủ hành động.
        String matched = proposalRepo
            .findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(caseId).stream()
            .map(ResolutionProposal::getOptionType)
            .filter(ot -> ot != null && ot.equalsIgnoreCase(type))
            .findFirst().orElse(null);
        if (matched == null)
            throw new AppException("Chưa có phương án nào thuộc loại này được đề xuất để chốt.", HttpStatus.BAD_REQUEST);

        Staff me = currentStaffOrNull() != null ? currentStaff() : null;
        // Ghi chú của RM (nếu có) ghép vào "Nhận định của RM" qua extraNote.
        String note = req.getNote() != null && !req.getNote().isBlank() ? req.getNote().trim() : null;
        applyFinalDecision(c, matched, "NORMAL", me, note);
        audit("UPDATE", c, null, "{\"finalDecisionType\":\"" + matched.replace("\"", "'") + "\",\"source\":\"NORMAL\"}");
        return toDto(c);
    }

    /**
     * Ghi Final Decision lên conflict — dùng CHUNG cho luồng thường (RM chốt) và
     * luồng Director (EscalationService gọi qua bean này). Đặt tại đây để đúng một
     * nơi biết cách set các cột finalDecision*, tránh nhân đôi logic.
     */
    @Transactional
    public void applyFinalDecision(Conflict c, String resolutionType, String source, Staff by, String extraNote) {
        c.setFinalDecisionType(resolutionType);
        c.setFinalDecisionSource(source);
        c.setFinalDecisionAt(OffsetDateTime.now());
        c.setFinalDecisionBy(by);
        // "Nhận định của RM" được cập nhật theo phương án đã chốt để hồ sơ vụ việc phản
        // ánh đúng hướng xử lý (yêu cầu người dùng).
        c.setRmAnalysis(mergeDecisionNote(c.getRmAnalysis(), resolutionType, source, extraNote));
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);
    }

    /** Nhãn tiếng Việt của một Resolution Type (đồng bộ với FE RESOLUTION_TYPE). */
    private static String resolutionLabel(String type) {
        if (type == null) return "";
        return switch (type.trim().toUpperCase()) {
            case "REBALANCE_ALLOCATION" -> "Cân bằng lại % phân bổ";
            case "ADJUST_TIMELINE" -> "Điều chỉnh timeline";
            case "SUBSTITUTE_STAFF" -> "Thay thế nhân sự";
            case "INITIATE_TRAINING" -> "Kế hoạch đào tạo";
            default -> type;
        };
    }

    /**
     * Ghép một dòng "[Phương án cuối]" vào Nhận định của RM, nêu rõ nguồn (Director hay
     * thống nhất) và loại phương án; kèm nội dung quyết định nếu có. Chống nhân đôi nếu
     * đã có dòng này (vd chạy lại reconcile).
     */
    private static String mergeDecisionNote(String existing, String type, String source, String extra) {
        String base = existing == null ? "" : existing.trim();
        if (base.contains("[Phương án cuối]")) return base;
        String srcLabel = "DIRECTOR".equals(source) ? "Director quyết định" : "Thống nhất (PM/RM/TL)";
        String note = "[Phương án cuối] " + srcLabel + ": " + resolutionLabel(type)
            + (extra != null && !extra.isBlank() ? " — " + extra.trim() : "");
        return base.isEmpty() ? note : base + "\n" + note;
    }

    /**
     * Đưa vụ việc TRỞ LẠI cho RM sau khi Director đã quyết: mọi conflict đang RAISING mà
     * escalation của nó đã DECIDED thì áp Final Decision (theo type suy ra được) và chuyển
     * RAISING → ANALYSING để RM/PM thực thi. Nhờ vậy dữ liệu cũ (đã quyết trước khi có
     * bước hội tụ Final Decision) cũng được mở khoá, không kẹt mãi ở "Đã trình lên".
     */
    @Transactional
    public void reconcileEscalatedDecisions() {
        for (EscalationCase e : escalationRepo.findAllByOrderByCreatedAtDesc()) {
            if (!"DECIDED".equals(e.getStatus())) continue;
            Conflict c = e.getConflictCase();
            if (c == null || !"RAISING".equals(c.getStatus())) continue;

            if (c.getFinalDecisionType() == null
                    && ResolutionPolicy.isValidResolutionType(e.getRecommendedOption())) {
                c.setFinalDecisionType(e.getRecommendedOption().trim().toUpperCase());
                c.setFinalDecisionSource("DIRECTOR");
                c.setFinalDecisionAt(e.getDecisionAt() != null ? e.getDecisionAt() : OffsetDateTime.now());
            }
            c.setRmAnalysis(mergeDecisionNote(c.getRmAnalysis(), c.getFinalDecisionType(),
                    "DIRECTOR", e.getDirectorDecision()));
            c.setStatus("ANALYSING");
            c.setUpdatedAt(OffsetDateTime.now());
            conflictRepo.save(c);
        }
    }

    /**
     * BACKEND ENFORCEMENT (rule #5): một hành động thực thi (sửa phân bổ / thay người)
     * chỉ được phép nếu KHỚP Final Decision đã chốt của MỌI vụ việc còn mở của nhân sự
     * bị ảnh hưởng. Có vụ việc đã chốt loại khác → chặn, không cho bypass bằng cách gọi
     * API trực tiếp. Vụ việc CHƯA chốt Final Decision thì không ràng buộc ở đây (giai
     * đoạn phân tích vẫn được điều chỉnh tự do).
     */
    public void assertActionAllowedForStaff(Integer staffId, ResolutionPolicy.ConflictAction requested) {
        for (Conflict c : conflictRepo.findAllByOrderByDetectedAtDesc()) {
            if (c.getStaff() == null || !c.getStaff().getStaffId().equals(staffId)) continue;
            if (c.getFinalDecisionType() == null) continue;
            if (!Set.of("DETECTED", "ANALYSING").contains(c.getStatus())) continue;
            if (ResolutionPolicy.allowedAction(c.getFinalDecisionType()) != requested) {
                throw new AppException(ResolutionPolicy.MISMATCH_MESSAGE, HttpStatus.CONFLICT);
            }
        }
    }

    public AllocationAnalysisDto analysis(Integer staffId) {
        // Con số dẫn dắt phân tích là ĐỈNH tải theo ngày; danh sách phân công bên
        // dưới chỉ để RM đối chiếu xem đoạn nào chồng nhau, không phải phép cộng.
        BigDecimal total = effortCalc.forDisplay(effortCalc.peakForConflictFromToday(staffId));
        List<AllocationAnalysisDto.AssignmentSummary> sums =
            assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> AllocationAnalysisDto.AssignmentSummary.builder()
                .assignmentId(a.getAssignmentId())
                .projectName(a.getProject().getProjectName())
                .startDate(a.getStartDate()).endDate(a.getEndDate())
                .allocationPercent(a.getAllocationPercent())
                // Số giờ kế hoạch tương ứng với %phân bổ hiện tại trên khoảng ngày của
                // phân công — để RM mở "Sửa phân bổ" là ô "Số giờ kế hoạch" đã điền sẵn
                // đúng khối lượng đang gánh (giờ = % × giờ chuẩn/ngày × số ngày công).
                .plannedHours(plannedHoursOf(a.getAllocationPercent(), a.getStartDate(), a.getEndDate()))
                .status(a.getStatus())
                .build()).collect(Collectors.toList());
        return AllocationAnalysisDto.builder().totalAllocation(total).assignments(sums).build();
    }

    /**
     * Quy đổi %phân bổ của một phân công trên khoảng [from,to] về SỐ GIỜ kế hoạch:
     * giờ = (% / 100) × giờ chuẩn mỗi ngày × số ngày công trong khoảng. Là nghịch đảo
     * của công thức effort dùng khi RM nhập số giờ ở "Sửa phân bổ", nên mở hộp thoại là
     * ô đã điền sẵn đúng khối lượng hiện tại (làm tròn tới 0.1 giờ cho gọn).
     */
    private BigDecimal plannedHoursOf(BigDecimal percent, java.time.LocalDate from, java.time.LocalDate to) {
        if (percent == null) return null;
        int days = workingDay.countWorkingDays(from, to);
        if (days <= 0) return null;
        return percent
            .multiply(BigDecimal.valueOf(workingDay.standardHoursPerDay()))
            .multiply(BigDecimal.valueOf(days))
            .divide(BigDecimal.valueOf(100), 1, java.math.RoundingMode.HALF_UP);
    }

    @Transactional
    public void propose(Long caseId, ProposeResolutionRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        // TL/PM/RM chỉ đề xuất được khi case đang ANALYSING. Riêng Director còn được
        // đề xuất thêm phương án khi vụ việc đã bị trình lên (RAISING) — Director tham
        // gia cùng bàn phương án thay vì chỉ nhận báo cáo và tự ra phán quyết.
        boolean isDirector = "DIRECTOR".equals(currentRole());
        boolean allowed = "ANALYSING".equals(c.getStatus())
            || (isDirector && "RAISING".equals(c.getStatus()));
        if (!allowed)
            throw new AppException("Case phải ở trạng thái ANALYSING (hoặc RAISING đối với Director) để đề xuất phương án", HttpStatus.BAD_REQUEST);

        ResolutionProposal p = ResolutionProposal.builder()
            .conflictCase(c)
            .proposedBy(currentStaff())
            .optionType(req.getOptionType())
            .description(req.getDescription())
            .responseStatus("Pending")
            .build();
        proposalRepo.save(p);
    }

    /**
     * SCR-36 Vote mode — bầu Approve/Reject trên một phương án.
     * Voting bị khoá khi conflict đã Resolved/Escalated/Closed (FDS).
     * Không cho phép vote 2 lần trên cùng phương án.
     */
    @Transactional
    public void castVote(Long proposalId, CastVoteRequest req) {
        ResolutionProposal p = proposalRepo.findById(proposalId)
            .orElseThrow(() -> new AppException("Không tìm thấy phương án đề xuất", HttpStatus.NOT_FOUND));
        Conflict c = p.getConflictCase();
        boolean isDirector = "DIRECTOR".equals(currentRole());
        // Case CLOSED thì ai cũng bị khoá. Case RAISING (đã trình lên Director): TL/PM/RM
        // không còn được bầu nữa, nhưng Director thì được — đây chính là vòng bầu chọn của
        // Director trên "Vụ việc trình lên", cùng cơ chế vote với TL/PM/RM.
        if ("CLOSED".equals(c.getStatus()) || ("RAISING".equals(c.getStatus()) && !isDirector)) {
            throw new AppException("Conflict đã kết thúc — không thể bầu thêm", HttpStatus.CONFLICT);
        }
        Staff me = currentStaff();
        // Ràng buộc DB uq_vote_conflict_voter: mỗi người chỉ được bầu MỘT phương án cho
        // CẢ vụ việc (không phải một phiếu mỗi phương án). Vẫn tôn trọng ràng buộc "chỉ
        // một lựa chọn" nhưng cho phép SỬA LỰA CHỌN: nếu người này đã bỏ phiếu trong vụ
        // việc rồi thì CẬP NHẬT chính phiếu đó (đổi phương án / đổi Duyệt-Từ chối) thay
        // vì tạo phiếu thứ hai (sẽ vi phạm UNIQUE → 500). Nút "Sửa lựa chọn" ở FE mở lại
        // hộp thoại bầu để đi vào nhánh cập nhật này.
        Vote v = voteRepo.findByConflictCase_ConflictCaseIdAndVoterStaff_StaffId(
                c.getConflictCaseId(), me.getStaffId())
            .orElseGet(() -> Vote.builder().conflictCase(c).voterStaff(me).build());
        v.setProposal(p);
        v.setResolveWay(ensureResolveWay(p.getOptionType()));
        v.setDecision(toDbDecision(req.getDecision()));
        v.setComment(req.getComment());
        voteRepo.save(v);
    }

    // ── Ánh xạ phiếu bầu UI (APPROVE/REJECT) ↔ DB chk_vote_decision (AGREE/DISAGREE/ABSTAIN) ──
    private static String toDbDecision(String d) {
        if (d == null) return "ABSTAIN";
        return switch (d.trim().toUpperCase()) {
            case "APPROVE", "AGREE" -> "AGREE";
            case "REJECT", "DISAGREE" -> "DISAGREE";
            default -> "ABSTAIN";
        };
    }

    private static String toUiDecision(String d) {
        if (d == null) return null;
        return switch (d.trim().toUpperCase()) {
            case "AGREE", "APPROVE" -> "APPROVE";
            case "DISAGREE", "REJECT" -> "REJECT";
            default -> d.trim().toUpperCase();
        };
    }

    /**
     * resolve_way (dictionary) ứng với Resolution Type của proposal.
     * Cột vote.resolve_way_id NOT NULL sẵn có trong DB nên phải set; lazily
     * seed dictionary nếu chưa có (code = optionType). Tránh phải sửa schema.
     */
    private ResolveWay ensureResolveWay(String optionType) {
        String code = (optionType == null || optionType.isBlank()) ? "OTHER" : optionType.trim();
        return resolveWayRepo.findByCode(code).orElseGet(() ->
            resolveWayRepo.save(ResolveWay.builder().code(code).name(code).active(true).build()));
    }

    @Transactional
    public void respond(Long caseId, Long proposalId, RespondProposalRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (Set.of("RAISING", "CLOSED").contains(c.getStatus()))
            throw new AppException("Vụ việc đã được trình lên hoặc đã đóng — không phản hồi được nữa", HttpStatus.CONFLICT);

        var p = proposalRepo.findById(proposalId)
            .orElseThrow(() -> new AppException("Không tìm thấy phương án đề xuất", HttpStatus.NOT_FOUND));

        p.setResponseStatus("Accept".equalsIgnoreCase(req.getAction()) ? "Accepted" : "Rejected");
        p.setRespondedBy(currentStaff());
        p.setRespondedAt(OffsetDateTime.now());
        if (req.getCounterComment() != null && !req.getCounterComment().isBlank()) {
            p.setDescription(p.getDescription() + "\n[Phản hồi] " + req.getCounterComment());
        }
        proposalRepo.save(p);
    }

    @Transactional
    public void close(Long caseId, CloseConflictRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (!"RESOLVE".equalsIgnoreCase(req.getAction()) && !"ESCALATE".equalsIgnoreCase(req.getAction()))
            throw new AppException("Thao tác không hợp lệ", HttpStatus.BAD_REQUEST);

        String oldStatus = c.getStatus();
        String auditAction;
        if ("RESOLVE".equalsIgnoreCase(req.getAction())) {
            boolean hasPending = proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(caseId)
                .stream().anyMatch(p -> "Pending".equals(p.getResponseStatus()));
            // Bỏ "cưỡng chế" (force): RM chỉ đóng được khi mọi phương án đã có phản hồi.
            if (hasPending)
                throw new AppException("Còn đề xuất chưa được phản hồi — hãy phản hồi hết trước khi đóng.",
                    HttpStatus.CONFLICT);
            // Rule #9: KHÔNG giả vờ resolve. Với xung đột quá tải, chỉ đóng khi tải thực
            // tế đã ≤ ngưỡng trên mọi NGÀY LÀM VIỆC (recalc theo working day; lịch cả tuần).
            // Ngoại lệ: nhân viên cốt lõi được phép vượt trần → không chặn đóng vì quá tải.
            if ("OVER_ALLOCATION".equals(c.getConflictType())
                    && effortCalc.isOverAllocated(c.getStaff(), effortCalc.peakForConflictFromToday(c.getStaff().getStaffId()))) {
                throw new AppException(
                    "Tải vẫn vượt ngưỡng trên ít nhất một ngày làm việc — chưa thể đánh dấu đã xử lý. "
                        + "Hãy thực thi phương án đã chốt (sửa phân bổ / thay người) cho tới khi hết quá tải.",
                    HttpStatus.CONFLICT);
            }
            c.setStatus("CLOSED");
            auditAction = "UPDATE";
        } else {
            c.setStatus("RAISING");
            auditAction = "ESCALATE";
        }
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);

        audit(auditAction, c,
            "{\"status\":\"" + oldStatus + "\"}",
            "{\"status\":\"" + c.getStatus() + "\"}");
    }

    /**
     * Thẻ số liệu trang chủ RM.
     *
     * <p>Trường {@code totalUtilization} của DTO giữ nguyên tên vì giao diện đang
     * đọc, nhưng nay mang nghĩa <b>ĐỈNH TẢI CAO NHẤT TRONG TRUNG TÂM</b>: mức tải
     * theo ngày lớn nhất mà một nhân sự bất kỳ phải gánh trong cửa sổ mặc định.
     * Cố ý KHÔNG dùng trung bình: chia đều cho toàn bộ nhân sự sẽ pha loãng người
     * đang gánh 200% vào giữa những người rảnh và cho ra một con số luôn đẹp,
     * đúng lúc cần báo động nhất. Cũng không chặn trần ở 100 — vượt trần là thông
     * tin phải nhìn thấy chứ không phải thứ để cắt ngọn.
     */
    public DashboardStatsDto getDashboardStats() {
        var allStaff = staffRepo.findAll();
        LocalDate today = LocalDate.now();
        // Một truy vấn cho cả trung tâm thay vì mỗi nhân sự một lần đi lại CSDL.
        Map<Integer, BigDecimal> peaks = effortCalc.peakUtilizationOf(
            allStaff.stream().map(Staff::getStaffId).collect(Collectors.toList()));

        long available = 0;
        long allocated = 0;
        long over = 0;
        BigDecimal highestPeak = BigDecimal.ZERO;

        for (var staff : allStaff) {
            BigDecimal peak = peaks.getOrDefault(staff.getStaffId(), BigDecimal.ZERO);
            switch (effortCalc.utilizationStatus(peak)) {
                case EffortCalculationService.STATUS_OVER -> over++;
                case EffortCalculationService.STATUS_ALLOCATED -> allocated++;
                default -> available++;
            }
            if (peak.compareTo(highestPeak) > 0) {
                highestPeak = peak;
            }
        }

        // GIAI ĐOẠN 4 — số liệu thật thay cho hardcode:
        long pendingReports = reportRepo.findAllByOrderByCreatedAtDesc().stream()
            .filter(r -> "SENT".equalsIgnoreCase(r.getStatus()))
            .count();
        long pendingRequests = hiringRequestRepo
            .findByStatusIgnoreCaseOrderByCreatedAtDesc("PENDING").size();
        long hiringWaiting = hiringRequestRepo.countAwaitingHrAction();
        long activePlans = assignmentRepo.findAll().stream()
            .filter(a -> !a.isDeleted() && a.getStatus() != null
                && ("Active".equalsIgnoreCase(a.getStatus()) || "Confirmed".equalsIgnoreCase(a.getStatus())))
            .count();

        return DashboardStatsDto.builder()
            .availableCount(available)
            .allocatedCount(allocated)
            .overCount(over)
            .pendingReportsCount(pendingReports)
            .totalUtilization(effortCalc.forDisplay(highestPeak).doubleValue())
            .pendingRequestsCount(pendingRequests)
            .activeAllocationPlansCount(activePlans)
            .hiringWaitingCount(hiringWaiting)
            .build();
    }

    public List<ResourcePoolDto> getDashboardResourcePool() {
        List<Staff> shown = staffRepo.findAll().stream().limit(10).collect(Collectors.toList());
        LocalDate today = LocalDate.now();
        Map<Integer, BigDecimal> peaks = effortCalc.peakUtilizationOf(
            shown.stream().map(Staff::getStaffId).collect(Collectors.toList()));

        return shown.stream().map(staff -> {
            String status = effortCalc.utilizationStatus(
                peaks.getOrDefault(staff.getStaffId(), BigDecimal.ZERO));

            List<String> projs = involvedProjects(staff.getStaffId());
            String activeProj = projs.isEmpty() ? "—" : projs.get(0);

            return ResourcePoolDto.builder()
                .id(staff.getStaffId().longValue())
                .name(staff.getFullName())
                .role(staff.getJobPosition() != null ? staff.getJobPosition().getName() : "—")
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : "—")
                .project(activeProj)
                .status(status)
                .build();
        }).collect(Collectors.toList());
    }

    public List<ConflictCaseDto> getDashboardRecentConflicts() {
        return conflictRepo.findAllByOrderByDetectedAtDesc().stream()
            .filter(c -> "DETECTED".equals(c.getStatus()) || "ANALYSING".equals(c.getStatus()))
            .map(this::toDto)
            .limit(5)
            .collect(Collectors.toList());
    }

    public List<PendingReportDto> getDashboardPendingReports() {
        // GIAI ĐOẠN 4 — báo cáo PENDING thật từ DB thay cho dữ liệu giả.
        return reportRepo.findAllByOrderByCreatedAtDesc().stream()
            .filter(r -> "SENT".equalsIgnoreCase(r.getStatus()))
            .limit(5)
            .map(r -> PendingReportDto.builder()
                .id(r.getReportId())
                .team(r.getProject() != null ? r.getProject().getProjectName()
                        : (r.getSenderStaff() != null ? r.getSenderStaff().getFullName() : "—"))
                .type(r.getReportType() != null ? r.getReportType().getName() : "—")
                .submitted(r.getCreatedAt() != null ? r.getCreatedAt().toString() : "")
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public void checkAndCreateConflictCase(Integer staffId) {
        BigDecimal peak = effortCalc.peakForConflictFromToday(staffId);

        if (effortCalc.isOverAllocated(peak)) {
            // RAISING = đã trình lên Director và đang TẠM DỪNG chờ quyết định cuối:
            // phải coi là "đã có vụ việc mở" để KHÔNG tạo lại bản trùng (tránh #5 RAISING
            // rồi rescan lại đẻ ra #6). Chỉ khi vụ việc đã CLOSED mới cho phép mở vụ mới.
            boolean exists = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
                .anyMatch(c -> c.getStaff().getStaffId().equals(staffId)
                    && Set.of("DETECTED", "ANALYSING", "RAISING").contains(c.getStatus()));

            if (!exists) {
                var staff = staffRepo.findById(staffId)
                    .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));

                Conflict newCase = Conflict.builder()
                    .staff(staff)
                    .conflictType("OVER_ALLOCATION")
                    .status("DETECTED")
                    .description("Hệ thống tự động phát hiện nhân sự " + staff.getFullName()
                        + " bị over-allocated với đỉnh tải đạt " + effortCalc.forDisplay(peak) + "%.")
                    .build();

                conflictRepo.save(newCase);
            }
        }
    }

    /**
     * B.43/B.44 — TÁI ĐÁNH GIÁ over-allocation của một nhân sự sau khi phân bổ thay
     * đổi (nhận thêm / đổi người / huỷ). Nếu vẫn quá tải → tạo case (nếu chưa có).
     * Nếu KHÔNG còn quá tải → TỰ ĐÓNG các case OVER_ALLOCATION đang mở
     * (DETECTED/ANALYSING) của nhân sự đó, để conflict cũ không còn "active" sai khi
     * tải đã về dưới ngưỡng (vd 120% → đổi người → 80%).
     *
     * <p>Không ghi audit ở đây để không phụ thuộc phiên đăng nhập (có thể được gọi
     * từ luồng nền); vẫn cập nhật updated_at để truy vết thời điểm.
     */
    @Transactional
    public void revaluateOverAllocation(Integer staffId) {
        BigDecimal peak = effortCalc.peakForConflictFromToday(staffId);
        if (effortCalc.isOverAllocated(peak)) {
            checkAndCreateConflictCase(staffId);
            return;
        }
        for (Conflict c : conflictRepo.findAllByOrderByDetectedAtDesc()) {
            if (c.getStaff() != null && c.getStaff().getStaffId().equals(staffId)
                    && "OVER_ALLOCATION".equals(c.getConflictType())
                    && Set.of("DETECTED", "ANALYSING").contains(c.getStatus())) {
                c.setStatus("CLOSED");
                c.setUpdatedAt(OffsetDateTime.now());
                conflictRepo.save(c);
            }
        }
    }

    /**
     * Quét TOÀN BỘ nhân sự, tái đánh giá over-allocation theo mức PHÂN BỔ hiện hành:
     * tạo case cho ai đang vượt trần và tự đóng case cũ của ai đã hết vượt. Gọi khi
     * RM/Director/HR mở màn danh sách xung đột, để cả những phân bổ KHÔNG đi qua luồng
     * duyệt acceptCandidate (dữ liệu seed/import, sửa tay) cũng được phát hiện — không
     * chỉ những lần vừa nhận ứng viên. Một nhân sự lỗi không được chặn cả lần quét.
     */
    @Transactional
    public void rescanOverAllocations() {
        for (Staff s : staffRepo.findAll()) {
            try {
                revaluateOverAllocation(s.getStaffId());
                // Dọn các bản trùng đã lỡ tạo trước khi có luật chống tạo lại.
                closeDuplicateOverAllocations(s.getStaffId());
            } catch (Exception ignore) {
                // bỏ qua để tiếp tục quét những người còn lại
            }
        }
    }

    /**
     * Dọn TRÙNG LẶP: mỗi nhân sự chỉ giữ MỘT vụ over-allocation đang mở. Ưu tiên giữ
     * vụ đã tiến xa nhất (RAISING &gt; ANALYSING &gt; DETECTED), cùng mức thì giữ vụ CŨ
     * nhất (id nhỏ hơn); các bản còn lại đóng như trùng lặp. Xử lý dữ liệu đã lỡ tạo
     * trùng (vd #5 RAISING + #6 DETECTED cùng một người) mà không thể đóng tay vì đang
     * quá tải. KHÔNG đụng tới vụ đã CLOSED.
     */
    @Transactional
    public void closeDuplicateOverAllocations(Integer staffId) {
        List<Conflict> open = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
            .filter(c -> c.getStaff() != null && c.getStaff().getStaffId().equals(staffId)
                && "OVER_ALLOCATION".equals(c.getConflictType())
                && Set.of("DETECTED", "ANALYSING", "RAISING").contains(c.getStatus()))
            .collect(Collectors.toList());
        if (open.size() <= 1) return;

        Conflict keep = open.stream().max(
            java.util.Comparator
                .comparingInt((Conflict c) -> switch (c.getStatus()) {
                    case "RAISING" -> 3;
                    case "ANALYSING" -> 2;
                    default -> 1;
                })
                .thenComparing(c -> -c.getConflictCaseId()))   // cùng mức: giữ id nhỏ nhất (cũ nhất)
            .orElse(open.get(0));

        for (Conflict c : open) {
            if (!c.getConflictCaseId().equals(keep.getConflictCaseId())) {
                c.setStatus("CLOSED");
                c.setUpdatedAt(OffsetDateTime.now());
                conflictRepo.save(c);
            }
        }
    }

    /**
     * Tự tạo conflict loại LEAVE_CONFLICT khi nhân sự được duyệt nghỉ phép trùng
     * với phân công đang hiệu lực (gọi từ LeaveRequestService.decide). Dedup theo
     * (staff, LEAVE_CONFLICT, DETECTED/ANALYSING) để không tạo trùng.
     */
    @Transactional
    public void createLeaveConflict(Integer staffId, String description) {
        boolean exists = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
            .anyMatch(c -> c.getStaff().getStaffId().equals(staffId)
                && "LEAVE_CONFLICT".equals(c.getConflictType())
                && Set.of("DETECTED", "ANALYSING").contains(c.getStatus()));
        if (exists) return;

        var staff = staffRepo.findById(staffId)
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));

        Conflict newCase = Conflict.builder()
            .staff(staff)
            .conflictType("LEAVE_CONFLICT")
            .status("DETECTED")
            .description(description)
            .build();
        conflictRepo.save(newCase);
    }

    @Transactional
    public ConflictCaseDto raiseFlag(RaiseConflictFlagRequest req) {
        Staff staff = currentStaff();
        String type = VALID_CONFLICT_TYPES.contains(req.getConflictType()) ? req.getConflictType() : "OTHER";

        Conflict newCase = Conflict.builder()
            .staff(staff)
            .conflictType(type)
            .status("DETECTED")
            .description("[Staff tự báo cáo] " + req.getDescription())
            .build();
        var saved = conflictRepo.save(newCase);

        audit("CREATE", saved, null, "{\"source\":\"StaffRaisedFlag\",\"conflictType\":\"" + type + "\"}");

        return toDto(saved);
    }
}
