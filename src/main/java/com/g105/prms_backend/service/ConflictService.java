package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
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
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.DashboardStatsDto;
import com.g105.prms_backend.model.dto.conflict.PendingReportDto;
import com.g105.prms_backend.model.dto.conflict.ProposalDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.RaiseConflictFlagRequest;
import com.g105.prms_backend.model.dto.conflict.ResourcePoolDto;
import com.g105.prms_backend.model.dto.conflict.RespondProposalRequest;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.ResolutionProposal;
import com.g105.prms_backend.model.entity.ResolveWay;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.model.entity.Vote;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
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
    private final EffortCalculationService effortCalc;     // nguồn duy nhất của mọi con số tải
    private final NotificationService notifications;       // FT-22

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

    // ── FT-22: xác định các bên cần báo cho một conflict ────────────────
    // Dùng lại đúng query của involvedProjects() để không thêm truy vấn mới.

    /** PM sở hữu các dự án mà nhân sự đang được phân bổ. */
    private List<Integer> involvedPmStaffIds(Integer staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getOwnerPm())
            .filter(pm -> pm != null)
            .map(Staff::getStaffId)
            .distinct().collect(Collectors.toList());
    }

    /** Team Lead quản lý nhân sự (có thể null nếu nhân sự chưa gắn phòng ban). */
    private Integer teamLeadStaffId(Staff staff) {
        if (staff == null || staff.getTeam() == null || staff.getTeam().getTeamLead() == null) {
            return null;
        }
        return staff.getTeam().getTeamLead().getStaffId();
    }

    /** UC-31 — báo RM (toàn bộ) và PM các dự án liên quan khi có conflict mới. */
    private void notifyConflictCreated(Conflict c) {
        Staff staff = c.getStaff();
        String title = "Xung đột phân bổ mới: " + staff.getFullName();
        String msg = c.getDescription();
        notifications.notifyRole("RESOURCE_MANAGER", NotificationService.EVT_CONFLICT_CREATED, title, msg);
        notifications.notifyStaffIds(involvedPmStaffIds(staff.getStaffId()),
            NotificationService.EVT_CONFLICT_CREATED, title, msg);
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

    private ConflictCaseDto toDto(Conflict c) {
        // Đỉnh tải theo ngày trong cửa sổ mặc định, KHÔNG phải tổng dồn mọi phân bổ:
        // hồ sơ vụ việc phải nói người này đang quá tải BÂY GIỜ, chứ không kể lại
        // những phân bổ đã hết hiệu lực từ năm ngoái.
        BigDecimal alloc = effortCalc.forDisplay(
            effortCalc.peakUtilizationFromToday(c.getStaff().getStaffId()));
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
            .build();
    }

    public List<ConflictCaseDto> list(String status) {
        String role = currentRole();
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

    public AllocationAnalysisDto analysis(Integer staffId) {
        // Con số dẫn dắt phân tích là ĐỈNH tải theo ngày; danh sách phân công bên
        // dưới chỉ để RM đối chiếu xem đoạn nào chồng nhau, không phải phép cộng.
        BigDecimal total = effortCalc.forDisplay(effortCalc.peakUtilizationFromToday(staffId));
        List<AllocationAnalysisDto.AssignmentSummary> sums =
            assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> AllocationAnalysisDto.AssignmentSummary.builder()
                .assignmentId(a.getAssignmentId())
                .projectName(a.getProject().getProjectName())
                .startDate(a.getStartDate()).endDate(a.getEndDate())
                .allocationPercent(a.getAllocationPercent())
                .status(a.getStatus())
                .build()).collect(Collectors.toList());
        return AllocationAnalysisDto.builder().totalAllocation(total).assignments(sums).build();
    }

    @Transactional
    public void propose(Long caseId, ProposeResolutionRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (!"ANALYSING".equals(c.getStatus()))
            throw new AppException("Case phải ở trạng thái ANALYSING để đề xuất phương án", HttpStatus.BAD_REQUEST);

        ResolutionProposal p = ResolutionProposal.builder()
            .conflictCase(c)
            .proposedBy(currentStaff())
            .optionType(req.getOptionType())
            .description(req.getDescription())
            .responseStatus("Pending")
            .build();
        proposalRepo.save(p);

        // UC-34 — báo các bên còn lại là có phương án mới để bỏ phiếu (UC-35).
        Staff subject = c.getStaff();
        String title = "Có phương án giải quyết mới cần bỏ phiếu";
        String msg = "Xung đột của " + subject.getFullName() + ": phương án \""
            + p.getOptionType() + "\" vừa được đề xuất. Vào màn Resolve Way để bỏ phiếu.";
        notifications.notifyRole("RESOURCE_MANAGER", NotificationService.EVT_RESOLUTION_PROPOSED, title, msg);
        notifications.notifyRole("DIRECTOR", NotificationService.EVT_RESOLUTION_PROPOSED, title, msg);
        notifications.notifyStaffIds(involvedPmStaffIds(subject.getStaffId()),
            NotificationService.EVT_RESOLUTION_PROPOSED, title, msg);
        notifications.notifyStaff(teamLeadStaffId(subject),
            NotificationService.EVT_RESOLUTION_PROPOSED, title, msg);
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
        if (Set.of("CLOSED", "RAISING").contains(c.getStatus())) {
            throw new AppException("Conflict đã kết thúc — không thể bầu thêm", HttpStatus.CONFLICT);
        }
        Staff me = currentStaff();
        if (voteRepo.findByProposal_ProposalIdAndVoterStaff_StaffId(proposalId, me.getStaffId()).isPresent()) {
            throw new AppException("Bạn đã bầu cho phương án này rồi", HttpStatus.CONFLICT);
        }
        Vote v = Vote.builder()
            .conflictCase(c)
            .proposal(p)
            .resolveWay(ensureResolveWay(p.getOptionType()))
            .voterStaff(me)
            .decision(toDbDecision(req.getDecision()))
            .comment(req.getComment())
            .build();
        voteRepo.save(v);

        // UC-35 — báo RM để chốt quyết định cuối (UC-37).
        //
        // BR-02 định nghĩa đồng thuận là "majority of the case's stakeholders", nhưng
        // code chưa có danh sách stakeholder của case nên không tính được majority.
        // Ở đây báo RM kèm số phiếu hiện tại mỗi khi có phiếu Duyệt — thà báo dư còn
        // hơn tự đặt ngưỡng sai. Khi BR-02 được hiện thực thì siết lại điều kiện này.
        if ("APPROVE".equals(toUiDecision(v.getDecision()))) {
            var votes = voteRepo.findByProposal_ProposalId(proposalId);
            long approve = votes.stream()
                .filter(x -> "APPROVE".equals(toUiDecision(x.getDecision()))).count();
            notifications.notifyRole("RESOURCE_MANAGER",
                NotificationService.EVT_RESOLUTION_ACCEPTED,
                "Phương án giải quyết có thêm phiếu duyệt",
                "Xung đột của " + c.getStaff().getFullName() + ": phương án \""
                    + p.getOptionType() + "\" đang có " + approve + "/" + votes.size()
                    + " phiếu duyệt. Kiểm tra xem đã đủ đồng thuận để chốt chưa (UC-37).");
        }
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
     * SCR-36 — resolve_way (dictionary) ứng với Resolution Type của proposal.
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
            if (hasPending && !req.isForce())
                throw new AppException("Còn đề xuất chưa được phản hồi", HttpStatus.CONFLICT);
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
            "{\"status\":\"" + c.getStatus() + "\",\"force\":" + req.isForce() + "}");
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
            allStaff.stream().map(Staff::getStaffId).collect(Collectors.toList()),
            today, today.plusDays(EffortCalculationService.DEFAULT_HORIZON_DAYS));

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
            shown.stream().map(Staff::getStaffId).collect(Collectors.toList()),
            today, today.plusDays(EffortCalculationService.DEFAULT_HORIZON_DAYS));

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
        BigDecimal peak = effortCalc.peakUtilizationFromToday(staffId);

        if (effortCalc.isOverAllocated(peak)) {
            boolean exists = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
                .anyMatch(c -> c.getStaff().getStaffId().equals(staffId)
                    && Set.of("DETECTED", "ANALYSING").contains(c.getStatus()));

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
                notifyConflictCreated(newCase);   // UC-31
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
        notifyConflictCreated(newCase);   // UC-31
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
        notifyConflictCreated(saved);   // UC-31

        return toDto(saved);
    }
}
