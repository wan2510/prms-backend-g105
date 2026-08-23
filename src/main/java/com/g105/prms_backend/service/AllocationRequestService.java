package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.allocationrequest.AllocationRequestDto;
import com.g105.prms_backend.model.dto.allocationrequest.CandidateWorkloadDto;
import com.g105.prms_backend.model.dto.allocationrequest.ConfirmAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.CreateAllocationRequestReq;
import com.g105.prms_backend.model.dto.allocationrequest.MatchingTeamDto;
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.RmAllocationGroupDto;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Department;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectMilestone;
import com.g105.prms_backend.model.entity.ProjectScope;
import com.g105.prms_backend.model.entity.SkillSet;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;
import com.g105.prms_backend.repository.TeamRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * SCR-47/48/49 — Allocation Request (BF-04).
 *
 * Vòng đời (khớp chk_ar_status, KHÔNG đổi schema — chỉ dùng lại PENDING vốn có
 * sẵn trong CHECK constraint nhưng trước đây không luồng nào sinh ra):
 *   PENDING    — PM tạo yêu cầu, chờ RM duyệt. 1 yêu cầu N người => tách thành
 *                N dòng, mỗi dòng 1 người.
 *   SUBMITTED  — RM đã duyệt, mở cho TL được chỉ định thấy trong hàng đợi.
 *   REVIEWED   — TL đã gửi 1 ứng viên (role STAFF, trong team TL) cho RM quyết định.
 *   ALLOCATED  — RM nhận ứng viên => sinh 1 dòng `allocation` (CONFIRMED), đồng
 *                bộ AssignedTo sang Azure nếu yêu cầu gắn task đã liên kết work item.
 *   CONFLICTED — TL báo không đáp ứng được nhân sự, HOẶC RM nhận một ứng viên
 *                đang vượt trần công suất (hệ thống tự phát hiện, không cần nút riêng).
 *   CANCELLED  — PM huỷ khi còn mở, hoặc RM từ chối ngay từ bước duyệt đầu.
 *   FULFILLED  — yêu cầu đã hoàn tất (đóng bởi luồng task/timesheet, không set ở đây).
 *
 * RM từ chối ứng viên (declineCandidate) => quay lại SUBMITTED để TL chọn người
 * khác; không dùng trạng thái mới nên không phải sửa CHECK constraint.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AllocationRequestService {

    /** Dấu nhận biết cảnh báo vượt công suất trong review_note (tránh ghi lặp). */
    private static final String OVER_CAPACITY_TAG = "[Vượt công suất]";

    /** Trạng thái allocation được tính vào công suất đang dùng. */
    private static final Set<String> ACTIVE_ALLOCATION = Set.of("confirmed", "active");

    private final AllocationRequestRepository reqRepo;
    private final ProjectRepository projectRepo;
    private final TaskRepository taskRepo;
    /** Milestone / scope của dự án — để gắn yêu cầu nguồn lực vào phần việc cụ thể. */
    private final MilestoneRepository milestoneRepo;
    private final ProjectScopeRepository scopeRepo;
    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    /** Định tuyến yêu cầu theo Vị trí → phòng ban phụ trách → Team Lead của phòng ban. */
    private final TeamRepository teamRepo;
    private final CurrentUserService currentUser;
    private final ConflictService conflictService;
    private final AuditService auditService;
    /** Nguồn DUY NHẤT tính công suất (đỉnh tải theo ngày) — không tự cộng dồn ở đây. */
    private final EffortCalculationService effortCalc;
    /** Đồng bộ người phụ trách sang Azure khi RM nhận ứng viên cho task có liên kết. */
    private final AzureDevOpsClient azure;

    @PersistenceContext
    private EntityManager em;

    // ── PM ──────────────────────────────────────────────────────────────

    @Transactional
    public AllocationRequestDto create(CreateAllocationRequestReq req) {
        Project project = projectRepo.findById(req.getProjectId())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));
        if (project.isDeleted()) {
            throw new AppException("Dự án đã bị xoá", HttpStatus.NOT_FOUND);
        }
        // Chỉ PM sở hữu dự án mới được tạo yêu cầu nguồn lực cho dự án đó.
        Integer me = currentUser.getStaff().getStaffId();
        if (project.getOwnerPm() == null || !me.equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM phụ trách dự án này", HttpStatus.FORBIDDEN);
        }
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải >= ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }

        // Giải resolve các tham chiếu tuỳ chọn 1 lần (dùng chung cho N request con).
        Task task = req.getTaskId() != null ? taskRepo.findById(req.getTaskId()).orElse(null) : null;
        if (task != null && task.getProject() != null
                && !task.getProject().getProjectId().equals(project.getProjectId())) {
            throw new AppException("Task được chọn không thuộc dự án này", HttpStatus.BAD_REQUEST);
        }

        // Milestone / scope (tuỳ chọn) — phải thuộc đúng dự án của yêu cầu.
        ProjectMilestone milestone = resolveMilestone(req.getMilestoneId(), project.getProjectId());
        ProjectScope scope = resolveScope(req.getScopeId(), project.getProjectId());

        // Khoảng thời gian của yêu cầu phải NẰM TRONG timeline đã lên sẵn: cửa sổ của
        // task nếu yêu cầu gắn với task, ngược lại là cửa sổ của dự án. Chặn cứng ở đây
        // để TL không bao giờ nhận được một yêu cầu lệch timeline.
        validateWindow(req.getStartDate(), req.getEndDate(), project, task);

        // Chuẩn hoá về danh sách "dòng nhu cầu". API cũ (1 vị trí) vẫn chạy nguyên vẹn:
        // nếu FE không gửi `lines` thì dựng 1 dòng từ các trường cấp cao.
        List<CreateAllocationRequestReq.PositionLine> lines = new ArrayList<>();
        if (req.getLines() != null && !req.getLines().isEmpty()) {
            lines.addAll(req.getLines());
        } else {
            CreateAllocationRequestReq.PositionLine legacy = new CreateAllocationRequestReq.PositionLine();
            legacy.setJobPositionId(req.getJobPositionId());
            legacy.setJobLevelId(req.getJobLevelId());
            legacy.setQuantity(req.getQuantity());
            lines.add(legacy);
        }

        // Một task chỉ được giao cho ĐÚNG MỘT người, nên yêu cầu gắn vào task cũng chỉ
        // được xin một người. Nếu cho xin nhiều, hệ thống sẽ sinh nhiều allocation cùng
        // trỏ vào một task và giờ kế hoạch của task không còn chia được cho ai — %effort
        // mất nghĩa ngay tại gốc. Cần nhiều người thì để trống ô Task: yêu cầu ở phạm vi
        // dự án vẫn nhận số lượng tuỳ ý.
        if (task != null) {
            int totalPeople = lines.stream()
                    .mapToInt(l -> (l.getQuantity() == null || l.getQuantity() < 1) ? 1 : l.getQuantity())
                    .sum();
            if (totalPeople != 1 || lines.size() != 1) {
                throw new AppException(
                        "Yêu cầu gắn với một task chỉ được xin đúng 1 người (một task chỉ giao cho một người). "
                                + "Cần nhiều người thì bỏ chọn Task để xin ở phạm vi dự án.",
                        HttpStatus.BAD_REQUEST);
            }
        }

        // 1 dòng cần N người => tách thành N AllocationRequest (mỗi cái 1 người) để
        // TL gán từng người và RM duyệt từng người. Tất cả bản ghi con của lần tạo
        // này chia sẻ một groupId (= id bản ghi con đầu tiên) và mỗi "dòng nhu cầu"
        // mang một positionNo — để RM xem cả "giỏ" ứng viên và đếm số lượng tuyển.
        List<AllocationRequest> createdAll = new ArrayList<>();
        int positionNo = 0;
        for (CreateAllocationRequestReq.PositionLine line : lines) {
            positionNo++;
            // Ràng buộc BẮT BUỘC theo nghiệp vụ: mỗi vị trí phải khai đủ Vị trí công
            // việc + Cấp bậc + ít nhất một Kỹ năng. Enforce ở BE (không chỉ FE) để
            // client gọi API tay cũng không lách được — thiếu là 400 kèm lý do rõ.
            // Kỹ năng của dòng: dùng riêng của dòng, nếu trống thì kế thừa kỹ năng chung.
            List<Integer> effSkillIds = (line.getSkillIds() != null && !line.getSkillIds().isEmpty())
                    ? line.getSkillIds() : req.getSkillIds();
            if (line.getJobPositionId() == null) {
                throw new AppException("Mỗi vị trí phải chọn Vị trí công việc.", HttpStatus.BAD_REQUEST);
            }
            if (line.getJobLevelId() == null) {
                throw new AppException("Mỗi vị trí phải chọn Cấp bậc yêu cầu.", HttpStatus.BAD_REQUEST);
            }
            if (effSkillIds == null || effSkillIds.isEmpty()) {
                throw new AppException("Mỗi vị trí yêu cầu ít nhất một kỹ năng bắt buộc.", HttpStatus.BAD_REQUEST);
            }
            JobPosition jobPosition = jobPositionRepo.findById(line.getJobPositionId())
                    .orElseThrow(() -> new AppException("Vị trí công việc không tồn tại", HttpStatus.BAD_REQUEST));
            JobLevel jobLevel = jobLevelRepo.findById(line.getJobLevelId())
                    .orElseThrow(() -> new AppException("Cấp bậc yêu cầu không tồn tại", HttpStatus.BAD_REQUEST));
            Set<SkillSet> skillPool = resolveSkillsStrict(effSkillIds);
            // TỰ ĐỊNH TUYẾN: PM không còn chọn TL. Hệ thống tìm phòng ban phụ trách
            // đúng Vị trí của dòng nhu cầu rồi đưa yêu cầu về TL của phòng ban đó.
            // Nếu chưa có phòng ban khớp (hoặc nhiều phòng ban), để null — findForTl
            // vẫn hiển thị đúng cho các TL có phòng ban khớp vị trí.
            Staff tl = routeTeamLead(jobPosition);

            // %effort KHÔNG do người dùng nhập: quy đổi từ số giờ kế hoạch của dòng
            // (hoặc giờ chung của yêu cầu) theo đúng công thức dùng cho task.
            BigDecimal hours = line.getPlannedHours() != null
                    ? line.getPlannedHours() : req.getPlannedHours();
            BigDecimal effort = effortCalc.reservationPercentFromHours(
                    hours, req.getStartDate(), req.getEndDate());

            int qty = (line.getQuantity() == null || line.getQuantity() < 1) ? 1 : line.getQuantity();
            for (int i = 0; i < qty; i++) {
                AllocationRequest ar = AllocationRequest.builder()
                        .project(project)
                        .requestedByPm(currentUser.getStaff())
                        .task(task)
                        .milestone(milestone)
                        .scope(scope)
                        .reviewedByTl(tl) // TL được định tuyến theo vị trí (null nếu chưa/nhiều phòng ban khớp)
                        .jobPosition(jobPosition)
                        .jobLevel(jobLevel)
                        .requiredSkills(new HashSet<>(skillPool))
                        .quantity(1)
                        .positionNo(positionNo)
                        .effortPercent(effort)
                        .startDate(req.getStartDate())
                        .endDate(req.getEndDate())
                        .requestNote(req.getRequestNote())
                        .status("PENDING")
                        .deleted(false)
                        .build();
                AllocationRequest saved = reqRepo.save(ar);
                auditEntity(saved, "CREATE", null, statusJson("PENDING"));
                createdAll.add(saved);
            }
        }
        if (createdAll.isEmpty()) {
            throw new AppException("Yêu cầu phải có ít nhất 1 vị trí nhân sự", HttpStatus.BAD_REQUEST);
        }
        // groupId = id của bản ghi con đầu tiên (duy nhất, không cần cột đếm riêng).
        Long groupId = createdAll.get(0).getId();
        for (AllocationRequest ar : createdAll) {
            ar.setGroupId(groupId);
        }
        reqRepo.saveAll(createdAll);
        return toDto(createdAll.get(0));
    }

    public List<AllocationRequestDto> listMine() {
        Integer me = currentUser.getStaff().getStaffId();
        return reqRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * PM SỬA lại yêu cầu của mình khi TL chưa gửi ứng viên (SUBMITTED/PENDING).
     * Từ REVIEWED trở đi thì khoá: TL đã chọn người dựa trên đúng bộ tiêu chí và
     * khoảng thời gian cũ, đổi ngầm phía dưới sẽ làm quyết định của TL thành sai.
     * Muốn sửa thì PM bấm Từ chối trước để yêu cầu về lại hàng đợi.
     */
    @Transactional
    public AllocationRequestDto update(Long id, UpdateAllocationRequestReq req) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);

        String st = up(ar.getStatus());
        if (!st.equals("SUBMITTED") && !st.equals("PENDING")) {
            throw new AppException(
                    "Chỉ sửa được yêu cầu TL chưa xử lý (hiện tại: " + label(st) + "). "
                            + "Nếu TL đã gửi ứng viên, hãy Từ chối để yêu cầu quay lại hàng đợi.",
                    HttpStatus.CONFLICT);
        }
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải >= ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
        BigDecimal effort = effortCalc.reservationPercentFromHours(
                req.getPlannedHours(), req.getStartDate(), req.getEndDate());

        Task task = req.getTaskId() != null ? taskRepo.findById(req.getTaskId()).orElse(null) : null;
        if (task != null && task.getProject() != null
                && !task.getProject().getProjectId().equals(ar.getProject().getProjectId())) {
            throw new AppException("Task được chọn không thuộc dự án này", HttpStatus.BAD_REQUEST);
        }
        // Khoảng thời gian mới vẫn phải nằm trong timeline task/dự án — như lúc tạo.
        validateWindow(req.getStartDate(), req.getEndDate(), ar.getProject(), task);

        // Sửa cũng phải giữ đủ ràng buộc như lúc tạo: Vị trí + Cấp bậc + ≥1 Kỹ năng.
        if (req.getJobPositionId() == null) {
            throw new AppException("Phải chọn Vị trí công việc.", HttpStatus.BAD_REQUEST);
        }
        if (req.getJobLevelId() == null) {
            throw new AppException("Phải chọn Cấp bậc yêu cầu.", HttpStatus.BAD_REQUEST);
        }
        if (req.getSkillIds() == null || req.getSkillIds().isEmpty()) {
            throw new AppException("Yêu cầu ít nhất một kỹ năng bắt buộc.", HttpStatus.BAD_REQUEST);
        }

        ar.setTask(task);
        ar.setMilestone(resolveMilestone(req.getMilestoneId(), ar.getProject().getProjectId()));
        ar.setScope(resolveScope(req.getScopeId(), ar.getProject().getProjectId()));
        JobPosition newJobPosition = jobPositionRepo.findById(req.getJobPositionId())
                .orElseThrow(() -> new AppException("Vị trí công việc không tồn tại", HttpStatus.BAD_REQUEST));
        ar.setJobPosition(newJobPosition);
        // Định tuyến lại TL theo VỊ TRÍ mới (PM không còn chỉ định TL bằng tay).
        ar.setReviewedByTl(routeTeamLead(newJobPosition));
        ar.setJobLevel(jobLevelRepo.findById(req.getJobLevelId())
                .orElseThrow(() -> new AppException("Cấp bậc yêu cầu không tồn tại", HttpStatus.BAD_REQUEST)));
        ar.setRequiredSkills(new HashSet<>(resolveSkillsStrict(req.getSkillIds())));
        ar.setEffortPercent(effort);
        ar.setStartDate(req.getStartDate());
        ar.setEndDate(req.getEndDate());
        ar.setRequestNote(req.getRequestNote());

        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "UPDATE", statusJson(st), statusJson(st));
        return toDto(saved);
    }

    @Transactional
    public AllocationRequestDto cancel(Long id) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);
        if (!isOpen(ar.getStatus())) {
            throw new AppException("Chỉ huỷ được yêu cầu đang mở (chưa phân bổ / chưa huỷ)", HttpStatus.CONFLICT);
        }
        String old = ar.getStatus();
        ar.setStatus("CANCELLED");
        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "CANCEL", statusJson(old), statusJson("CANCELLED"));
        return toDto(saved);
    }

    // ── TL ──────────────────────────────────────────────────────────────

    /**
     * Hộp thư của TL đang đăng nhập (SCR-48). Chỉ hiện các yêu cầu PM đã chỉ định
     * cho chính TL này, cộng các yêu cầu chưa chỉ định TL (dữ liệu cũ / PM để trống)
     * để không có yêu cầu nào bị "rơi" khỏi hàng đợi.
     */
    public List<AllocationRequestDto> listForTl(String status) {
        Integer me = currentUser.getStaff().getStaffId();
        String filter = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim() : null;
        return reqRepo.findForTl(me, filter).stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * Tải công việc của từng ứng viên trong team TL, tính theo ĐÚNG khoảng thời gian
     * của yêu cầu này — để TL thấy trước ai đang bận ở dự án nào, còn bao nhiêu %,
     * thay vì chọn xong mới bị chặn.
     */
    public List<CandidateWorkloadDto> candidatesForTl(Long id) {
        Staff tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);
        // HIỂN THỊ TẤT CẢ nhân sự STAFF trong team, KÈM cờ eligibility (đủ/không đủ
        // điều kiện về vị trí/kỹ năng/cấp bậc) — thay vì lọc bỏ người không đủ. FE
        // tách 2 nhóm: người phù hợp (chọn được) và người không đủ (khoá + nêu lý do),
        // để TL hiểu VÌ SAO không chọn được thay vì thấy họ biến mất. BE vẫn re-validate
        // ở confirm/change (assertEligible) nên không thể lách. Sắp người ĐỦ ĐIỀU KIỆN
        // và còn công suất lên đầu cho dễ chọn.
        return staffRepo.findStaffCandidatesByTeamLead(tl.getStaffId()).stream()
                .map(s -> workloadOf(s, ar))
                .sorted(java.util.Comparator
                        .comparing(CandidateWorkloadDto::isEligible).reversed()
                        .thenComparing(CandidateWorkloadDto::isAvailable, java.util.Comparator.reverseOrder()))
                .collect(Collectors.toList());
    }

    /**
     * PM xem tải của ứng viên TL đã gửi, trước khi bấm duyệt. Trả về danh sách 1
     * phần tử để dùng chung component hiển thị với màn TL.
     */
    public List<CandidateWorkloadDto> candidateWorkloadForPm(Long id) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);
        Staff candidate = ar.getRequestedStaff();
        if (candidate == null) {
            return List.of();
        }
        return List.of(workloadOf(candidate, ar));
    }

    /**
     * TL GỬI ứng viên cho RM (SCR-48): chọn 1 nhân sự role STAFF trong team →
     * đặt yêu cầu REVIEWED (chờ RM quyết định). CHƯA sinh allocation — allocation
     * chỉ sinh khi RM nhận (acceptCandidate). Chỉ gửi được khi yêu cầu đang
     * SUBMITTED — tức RM đã duyệt yêu cầu và mở cho TL.
     */
    @Transactional
    public AllocationRequestDto confirm(Long id, ConfirmAllocationReq req) {
        Staff tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        // Chỉ TL được PM chỉ định mới chọn được người cho yêu cầu này.
        requireAssignedTl(ar, tl);
        String st = up(ar.getStatus());
        if (!st.equals("SUBMITTED")) {
            throw new AppException(
                    "Chỉ gửi được ứng viên cho yêu cầu RM đã duyệt (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        Staff candidate = resolveCandidate(ar, tl, req.getCandidateStaffId());

        String old = ar.getStatus();
        ar.setRequestedStaff(candidate);
        ar.setReviewedByTl(tl);
        ar.setReviewNote(withWarning(capacityWarning(candidate, ar), req.getNote()));
        ar.setStatus("REVIEWED"); // TL đã gửi ứng viên, chờ RM quyết định
        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "SEND_CANDIDATE", statusJson(old), statusJson("REVIEWED"));
        return toDto(saved);
    }

    /**
     * TL ĐỔI LẠI ứng viên đã gửi, khi RM chưa quyết định (REVIEWED). Trước đây TL
     * phải chờ RM bấm Từ chối mới chọn lại được người — chọn nhầm là kẹt. Trạng
     * thái giữ nguyên REVIEWED, chỉ thay người và ghi chú.
     */
    @Transactional
    public AllocationRequestDto changeCandidate(Long id, ConfirmAllocationReq req) {
        Staff tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);

        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ đổi được ứng viên khi yêu cầu đang chờ RM quyết định (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }

        Staff previous = ar.getRequestedStaff();
        if (previous != null && previous.getStaffId().equals(req.getCandidateStaffId())) {
            throw new AppException("Ứng viên mới trùng với ứng viên đã gửi", HttpStatus.BAD_REQUEST);
        }

        Staff candidate = resolveCandidate(ar, tl, req.getCandidateStaffId());

        ar.setRequestedStaff(candidate);
        ar.setReviewedByTl(tl);
        ar.setReviewNote(withWarning(capacityWarning(candidate, ar), req.getNote()));
        AllocationRequest saved = reqRepo.save(ar);
        // Trạng thái không đổi (REVIEWED → REVIEWED) nên audit ghi lại NGƯỜI bị thay:
        // JSON dựng bằng candidateJson(...) thay vì statusJson(...).
        auditEntity(saved, "CHANGE_CANDIDATE",
                previous != null ? candidateJson(previous.getFullName()) : null,
                candidateJson(candidate.getFullName()));
        return toDto(saved);
    }

    /**
     * Quy tắc KHỚP yêu cầu (Vị trí / Kỹ năng / Level), dùng cho cả hiển thị (workloadOf)
     * lẫn chặn cứng (assertEligible ở confirm/change):
     *  - Vị trí (job position): phải trùng đúng vị trí yêu cầu (nếu yêu cầu có chỉ định).
     *  - Kỹ năng: ứng viên phải có TẤT CẢ kỹ năng bắt buộc của yêu cầu.
     *  - Level: cấp bậc ứng viên phải ĐẠT TỐI THIỂU cấp bậc yêu cầu (sort_order >=).
     */

    /** Ném lỗi 400 nếu ứng viên không khớp Vị trí / Kỹ năng / Level yêu cầu. */
    private void assertEligible(Staff candidate, AllocationRequest ar) {
        String err = eligibilityError(candidate, ar);
        if (err != null) {
            throw new AppException(err, HttpStatus.BAD_REQUEST);
        }
    }

    /** Trả về thông báo lỗi ràng buộc đầu tiên gặp phải, hoặc null nếu ứng viên hợp lệ. */
    private String eligibilityError(Staff candidate, AllocationRequest ar) {
        // Vị trí: khớp cứng.
        if (ar.getJobPosition() != null) {
            Integer need = ar.getJobPosition().getJobPositionId();
            Integer has = candidate.getJobPosition() != null ? candidate.getJobPosition().getJobPositionId() : null;
            if (!need.equals(has)) {
                return candidate.getFullName() + " không đúng vị trí yêu cầu ("
                        + ar.getJobPosition().getName() + ").";
            }
        }
        // Kỹ năng: phải có đủ mọi kỹ năng bắt buộc.
        if (ar.getRequiredSkills() != null && !ar.getRequiredSkills().isEmpty()) {
            Set<Integer> have = candidate.getSkills() == null ? Set.of()
                    : candidate.getSkills().stream().map(SkillSet::getSkillsetId).collect(Collectors.toSet());
            List<String> missing = ar.getRequiredSkills().stream()
                    .filter(rs -> !have.contains(rs.getSkillsetId()))
                    .map(SkillSet::getName)
                    .collect(Collectors.toList());
            if (!missing.isEmpty()) {
                return candidate.getFullName() + " thiếu kỹ năng bắt buộc: " + String.join(", ", missing) + ".";
            }
        }
        // Level: đạt tối thiểu (sort_order càng cao càng cao cấp).
        if (ar.getJobLevel() != null) {
            if (candidate.getJobLevel() == null
                    || candidate.getJobLevel().getSortOrder() < ar.getJobLevel().getSortOrder()) {
                return candidate.getFullName() + " chưa đạt cấp bậc tối thiểu yêu cầu ("
                        + ar.getJobLevel().getName() + ").";
            }
        }
        return null;
    }

    /**
     * Kiểm tra chung cho cả gửi ứng viên lần đầu (confirm) và đổi ứng viên
     * (changeCandidate): đúng team, đúng vị trí/kỹ năng/level, chưa bị gửi cho yêu
     * cầu khác cùng dự án, và còn đủ công suất trong khoảng thời gian của yêu cầu.
     */
    private Staff resolveCandidate(AllocationRequest ar, Staff tl, Integer candidateStaffId) {
        // Ứng viên phải là nhân sự role STAFF thuộc team TL (loại TL & role khác).
        boolean valid = staffRepo.findStaffCandidatesByTeamLead(tl.getStaffId()).stream()
                .anyMatch(s -> s.getStaffId().equals(candidateStaffId));
        if (!valid) {
            throw new AppException("Ứng viên phải là nhân viên (role STAFF) thuộc team bạn phụ trách",
                    HttpStatus.FORBIDDEN);
        }
        Staff candidate = staffRepo.findById(candidateStaffId)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự ứng viên", HttpStatus.NOT_FOUND));

        // Ràng buộc CỨNG theo yêu cầu: đúng Vị trí, đủ Kỹ năng, và Level đạt tối thiểu.
        assertEligible(candidate, ar);

        // Chặn double-booking trong CÙNG dự án — nhưng chỉ khi KHOẢNG THỜI GIAN GIAO
        // NHAU. Luật cũ chặn theo trạng thái yêu cầu (REVIEWED/ALLOCATED/FULFILLED)
        // mà bỏ qua thời gian, nên một người từng làm xong việc hồi tháng 4 sẽ bị cấm
        // nhận việc mới của chính dự án đó mãi mãi: trạng thái yêu cầu là dấu mốc vòng
        // đời, nó ở lại ALLOCATED vĩnh viễn kể cả khi công việc đã hoàn thành và công
        // suất đã được trả lại. Thứ thật sự giữ chỗ là dòng allocation, và dòng đó có
        // trạng thái riêng (CONFIRMED/ACTIVE -> COMPLETED).
        //
        // Hai chốt tách rời vì hai nguồn giữ chỗ khác bản chất:
        //   (1) yêu cầu khác đang chờ PM duyệt — chưa sinh allocation nên phép kiểm
        //       tra theo allocation không nhìn thấy;
        //   (2) allocation đang hiệu lực — đúng luật mà bước PM duyệt áp dụng, kiểm
        //       ngay ở đây để TL không gửi lên một người mà PM chắc chắn không duyệt được.
        AllocationRequest pending = reqRepo
                .findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(ar.getProject().getProjectId())
                .stream()
                .filter(o -> !o.getId().equals(ar.getId()))
                .filter(o -> "REVIEWED".equals(up(o.getStatus())))
                .filter(o -> o.getRequestedStaff() != null
                        && o.getRequestedStaff().getStaffId().equals(candidate.getStaffId()))
                .filter(o -> overlaps(o.getStartDate(), o.getEndDate(), ar.getStartDate(), ar.getEndDate()))
                .findFirst().orElse(null);
        if (pending != null) {
            throw new AppException(
                    candidate.getFullName() + " đang chờ PM duyệt ở yêu cầu #" + pending.getId()
                            + " của dự án này (" + pending.getStartDate() + " → " + pending.getEndDate()
                            + "), trùng thời gian với yêu cầu bạn đang xử lý. "
                            + "Hãy chọn người khác, hoặc đợi PM quyết định yêu cầu kia.",
                    HttpStatus.CONFLICT);
        }

        Allocation clash = activeAllocationsOf(candidate.getStaffId()).stream()
                .filter(a -> a.getProject() != null
                        && a.getProject().getProjectId().equals(ar.getProject().getProjectId()))
                .filter(a -> overlaps(a.getStartDate(), a.getEndDate(), ar.getStartDate(), ar.getEndDate()))
                .findFirst().orElse(null);
        if (clash != null) {
            throw new AppException(
                    candidate.getFullName() + " đã có phân bổ đang hiệu lực trong dự án này ("
                            + clash.getStartDate() + " → " + clash.getEndDate()
                            + "), trùng thời gian với yêu cầu bạn đang xử lý. "
                            + "Hãy chọn người khác, hoặc đổi khoảng thời gian của yêu cầu.",
                    HttpStatus.CONFLICT);
        }

        // KHÔNG chặn vượt trần công suất ở đây nữa — chỉ hard block duy nhất còn lại
        // là trùng phân bổ trong cùng dự án (kiểm ở approve()). Cảnh báo công suất do
        // caller lấy qua capacityWarning() và ghi vào reviewNote.
        return candidate;
    }

    // ── RM: nhận / từ chối ứng viên TL gửi (bước quyết định cuối) ────────

    /**
     * RM NHẬN ứng viên TL gửi (REVIEWED → ALLOCATED): kiểm tra trùng phân bổ
     * và trần công suất, sinh 1 dòng allocation cho ứng viên rồi chạy kiểm tra
     * over-allocation (GBR-01). RM duyệt được yêu cầu của MỌI PM, không đòi
     * ownership.
     *
     * <p>"Nhận nhưng nhân sự bị xung đột" KHÔNG phải một nút riêng: nếu ứng
     * viên đang vượt trần công suất, {@link #capacityWarning} vẫn ghi cảnh báo
     * vào reviewNote, và {@code checkAndCreateConflictCase} bên dưới tự sinh
     * một conflict case ngay sau khi allocation được tạo — RM vẫn bấm đúng MỘT
     * nút "Nhận", hệ thống tự biết có xung đột hay không và tự mở hồ sơ xung
     * đột (RM xử lý tiếp ở màn "Xung đột phân bổ") thay vì bắt RM tự đánh giá
     * rồi chọn nhầm nút.
     */
    @Transactional
    public AllocationRequestDto acceptCandidate(Long id) {
        AllocationRequest ar = getActive(id);
        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ duyệt được yêu cầu TL đã gửi ứng viên (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        Staff candidate = ar.getRequestedStaff();
        if (candidate == null) {
            throw new AppException("Yêu cầu chưa có ứng viên do TL đề xuất", HttpStatus.CONFLICT);
        }

        // Chặn phân bổ trùng: cùng nhân sự + cùng dự án + trùng khoảng thời gian.
        boolean duplicated = activeAllocationsOf(candidate.getStaffId()).stream()
                .filter(a -> a.getProject() != null
                        && a.getProject().getProjectId().equals(ar.getProject().getProjectId()))
                .anyMatch(a -> overlaps(a.getStartDate(), a.getEndDate(), ar.getStartDate(), ar.getEndDate()));
        if (duplicated) {
            throw new AppException(
                    candidate.getFullName() + " đã có phân bổ trùng thời gian trong dự án này.",
                    HttpStatus.CONFLICT);
        }

        // KHÔNG chặn vượt trần công suất nữa: nếu TL đã cố ý chọn người quá tải thì
        // PM vẫn duyệt được, và conflict over-allocation sẽ được sinh ngay bên dưới.
        // (Nếu chỉ nới ở bước TL gửi mà vẫn chặn ở đây thì yêu cầu sẽ kẹt cứng ở
        // REVIEWED — TL chọn được nhưng không ai duyệt nổi.)
        String overWarning = capacityWarning(candidate, ar);

        // Giữ quy tắc "một task một người" ở đúng chỗ nó có thể bị phá: đây là nơi
        // duy nhất sinh allocation gắn task_id.
        Long taskId = ar.getTask() != null ? ar.getTask().getTaskId() : null;
        if (taskId != null) {
            Task target = ar.getTask();
            Staff current = target.getAssignedStaff();
            if (current != null && !current.getStaffId().equals(candidate.getStaffId())) {
                throw new AppException(
                        "Task \"" + target.getTitle() + "\" đang được giao cho " + current.getFullName()
                                + ". Một task chỉ giao cho một người — hãy gỡ người cũ khỏi task, "
                                + "hoặc tạo task riêng cho " + candidate.getFullName() + ".",
                        HttpStatus.CONFLICT);
            }
            if (assignmentRepo.countOtherActiveAllocationsOnTask(taskId, candidate.getStaffId()) > 0) {
                throw new AppException(
                        "Task này đã có một phân bổ đang hiệu lực cho người khác. "
                                + "Một task chỉ giao cho một người.",
                        HttpStatus.CONFLICT);
            }
            // Yêu cầu nói rõ "cần người cho task này" và PM vừa duyệt một người cụ thể,
            // nên gán luôn vào task. Để PM phải vào màn khác gán tay một lần nữa thì
            // task và allocation có thể lệch nhau, và task không có người thì giờ kế
            // hoạch của nó không được tính vào tải của ai cả.
            if (current == null) {
                target.setAssignedStaff(candidate);
                taskRepo.save(target);
            }
        }

        // Sinh 1 dòng allocation (CONFIRMED). Native INSERT vì entity Allocation
        // không map task_id/allocation_request_id.
        if (taskId != null) {
            em.createNativeQuery("INSERT INTO allocation (allocation_request_id, staff_id, project_id, task_id, "
                    + "effort_percent, start_date, end_date, status, azure_sync_status) "
                    + "VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9)")
                    .setParameter(1, ar.getId())
                    .setParameter(2, candidate.getStaffId())
                    .setParameter(3, ar.getProject().getProjectId())
                    .setParameter(4, taskId)
                    .setParameter(5, ar.getEffortPercent())
                    .setParameter(6, ar.getStartDate())
                    .setParameter(7, ar.getEndDate())
                    .setParameter(8, "CONFIRMED")
                    .setParameter(9, "NOT_REQUIRED")
                    .executeUpdate();
        } else {
            em.createNativeQuery("INSERT INTO allocation (allocation_request_id, staff_id, project_id, "
                    + "effort_percent, start_date, end_date, status, azure_sync_status) "
                    + "VALUES (?1,?2,?3,?4,?5,?6,?7,?8)")
                    .setParameter(1, ar.getId())
                    .setParameter(2, candidate.getStaffId())
                    .setParameter(3, ar.getProject().getProjectId())
                    .setParameter(4, ar.getEffortPercent())
                    .setParameter(5, ar.getStartDate())
                    .setParameter(6, ar.getEndDate())
                    .setParameter(7, "CONFIRMED")
                    .setParameter(8, "NOT_REQUIRED")
                    .executeUpdate();
        }

        ar.setStatus("ALLOCATED");
        // Giữ dấu vết "đã duyệt dù biết vượt công suất" để RM/Director hiểu vì sao
        // conflict bên dưới xuất hiện. Bước TL gửi ứng viên thường đã ghi cảnh báo
        // này rồi, nên chỉ thêm khi chưa có để không lặp hai lần.
        if (overWarning != null
                && (ar.getReviewNote() == null || !ar.getReviewNote().contains(OVER_CAPACITY_TAG))) {
            ar.setReviewNote(withWarning(overWarning, ar.getReviewNote()));
        }

        // GBR-01: sau khi sinh allocation, tự kiểm tra over-allocation của ứng viên.
        // em.flush() để truy vấn tính tải thấy dòng vừa INSERT.
        em.flush();
        // B.43/B.44: tái đánh giá — tạo conflict nếu vượt trần, tự đóng nếu đã hết.
        conflictService.revaluateOverAllocation(candidate.getStaffId());

        // Đồng bộ người phụ trách sang Azure DevOps theo EMAIL, nếu yêu cầu này
        // gắn 1 task đã có work item liên kết. Cố ý KHÔNG chặn việc nhận ứng
        // viên nếu Azure lỗi/chưa cấu hình — allocation trong PRMS đã là sự
        // thật, Azure chỉ là bản phản chiếu; lỗi đồng bộ chỉ ghi cảnh báo vào
        // reviewNote để RM biết mà tự đồng bộ tay sau.
        if (taskId != null && ar.getTask() != null && ar.getTask().getAzureWorkItemId() != null
                && azure.isConfigured()) {
            try {
                azure.assignWorkItem(ar.getTask().getAzureWorkItemId(), candidate.getEmail());
            } catch (Exception ex) {
                log.warn("Không đồng bộ được AssignedTo lên Azure cho work item {}: {}",
                        ar.getTask().getAzureWorkItemId(), ex.getMessage());
                ar.setReviewNote(withWarning(
                        "[Azure] Không đồng bộ được người phụ trách lên work item — tự đổi tay trên Azure nếu cần.",
                        ar.getReviewNote()));
            }
        }

        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "APPROVE", statusJson("REVIEWED"), statusJson("ALLOCATED"));
        return toDto(saved);
    }

    @Transactional
    public AllocationRequestDto raiseConflict(Long id, RaiseConflictReq req) {
        Staff tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);
        String st = up(ar.getStatus());
        // PENDING nay là "chờ RM duyệt yêu cầu" — TL chưa thấy được yêu cầu ở
        // trạng thái này (listForTl chỉ hiện SUBMITTED trở lên), nên bỏ PENDING
        // khỏi điều kiện cho phép, chỉ còn SUBMITTED (TL đang cầm, chưa gửi ai).
        if (!st.equals("SUBMITTED")) {
            throw new AppException("Yêu cầu đã được xử lý (hiện tại: " + label(st) + ")", HttpStatus.CONFLICT);
        }
        ar.setReviewedByTl(tl);
        ar.setReviewNote(req != null ? req.getNote() : null);
        ar.setStatus("CONFLICTED");
        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "RAISE_CONFLICT", statusJson(st), statusJson("CONFLICTED"));
        return toDto(saved);
    }

    // ── RM: duyệt yêu cầu trước khi tới TL, và quyết định cuối trên ứng viên TL gửi ──
    // Trước đây PM vừa tạo yêu cầu vừa duyệt ứng viên cuối cùng (approve()/reject()
    // ở trên) — PM tự quyết cho chính dự án của mình. Nay tách làm hai người:
    //   PM tạo (PENDING) → RM duyệt yêu cầu (SUBMITTED, mở cho TL thấy)
    //     → TL chọn ứng viên (REVIEWED) → RM quyết định cuối (ALLOCATED / SUBMITTED lại).
    // RM không phải chủ sở hữu yêu cầu như PM, nên các hàm dưới đây KHÔNG gọi
    // requireOwnerPm — RM có quyền xử lý yêu cầu của MỌI PM.

    /** Hộp thư của RM — mặc định PENDING + REVIEWED (hai điểm cần RM hành động). */
    public List<AllocationRequestDto> listForRm(String status) {
        String filter = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? status.trim() : null;
        return reqRepo.findForRm(filter).stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * RM DUYỆT một yêu cầu nguồn lực vừa tạo (PENDING → SUBMITTED): mở yêu cầu
     * cho TL được chỉ định nhìn thấy trong hàng đợi của họ. Đây là cửa gác đầu
     * tiên — RM xác nhận nhu cầu là hợp lý trước khi TL mất công tìm người.
     */
    @Transactional
    public AllocationRequestDto approveRequest(Long id) {
        AllocationRequest ar = getActive(id);
        String st = up(ar.getStatus());
        if (!st.equals("PENDING")) {
            throw new AppException(
                    "Chỉ duyệt được yêu cầu đang chờ RM duyệt (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        ar.setStatus("SUBMITTED");
        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "RM_APPROVE_REQUEST", statusJson("PENDING"), statusJson("SUBMITTED"));
        return toDto(saved);
    }

    /**
     * RM TỪ CHỐI một yêu cầu nguồn lực (PENDING → CANCELLED), kèm lý do bắt
     * buộc để PM biết đường sửa lại. Không sinh allocation, không mở cho TL.
     */
    @Transactional
    public AllocationRequestDto rejectRequest(Long id, RejectAllocationReq req) {
        AllocationRequest ar = getActive(id);
        String st = up(ar.getStatus());
        if (!st.equals("PENDING")) {
            throw new AppException(
                    "Chỉ từ chối được yêu cầu đang chờ RM duyệt (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        String reason = (req != null && req.getReason() != null && !req.getReason().isBlank())
                ? req.getReason().trim() : null;
        if (reason == null) {
            throw new AppException("Cần nêu lý do khi từ chối yêu cầu nguồn lực", HttpStatus.BAD_REQUEST);
        }
        ar.setReviewNote("RM từ chối yêu cầu: " + reason);
        ar.setStatus("CANCELLED");
        AllocationRequest saved = reqRepo.save(ar);
        auditEntity(saved, "RM_REJECT_REQUEST", statusJson("PENDING"), statusJson("CANCELLED"));
        return toDto(saved);
    }

    /**
     * RM xem tải/hồ sơ của ứng viên TL đã gửi cho MỘT yêu cầu bất kỳ (không cần
     * là PM sở hữu) — cùng dữ liệu CandidateWorkloadDto với màn PM cũ (đỉnh tải
     * theo ngày, việc đang chồng lịch, có bị chặn cứng hay không), phục vụ RM
     * "đánh giá mức độ phù hợp" trước khi quyết định.
     */
    public List<CandidateWorkloadDto> candidatesForRm(Long id) {
        AllocationRequest ar = getActive(id);
        Staff candidate = ar.getRequestedStaff();
        if (candidate == null) {
            return List.of();
        }
        return List.of(workloadOf(candidate, ar));
    }

    /**
     * Màn RM xử lý một NHÓM yêu cầu (giỏ thẻ ứng viên + đếm số lượng tuyển). Nhận id
     * của một yêu cầu con bất kỳ trong nhóm rồi dựng lại cả nhóm theo groupId.
     */
    public RmAllocationGroupDto rmGroupView(Long id) {
        AllocationRequest anchor = getActive(id);
        List<AllocationRequest> group = anchor.getGroupId() != null
                ? reqRepo.findByGroupIdAndDeletedFalseOrderByIdAsc(anchor.getGroupId())
                : new ArrayList<>(List.of(anchor));

        // Gom theo Vị trí + Cấp bậc để đếm số lượng tuyển (requested/approved/...).
        java.util.LinkedHashMap<String, RmAllocationGroupDto.PositionBucket> buckets = new java.util.LinkedHashMap<>();
        for (AllocationRequest r : group) {
            Integer posId = r.getJobPosition() != null ? r.getJobPosition().getJobPositionId() : null;
            Integer lvlId = r.getJobLevel() != null ? r.getJobLevel().getJobLevelId() : null;
            String key = posId + "|" + lvlId;
            RmAllocationGroupDto.PositionBucket b = buckets.get(key);
            if (b == null) {
                b = RmAllocationGroupDto.PositionBucket.builder()
                        .jobPositionId(posId)
                        .jobPositionName(r.getJobPosition() != null ? r.getJobPosition().getName() : null)
                        .jobLevelId(lvlId)
                        .jobLevelName(r.getJobLevel() != null ? r.getJobLevel().getName() : null)
                        .requested(0).approved(0).inReview(0).rejected(0).remaining(0)
                        .build();
                buckets.put(key, b);
            }
            b.setRequested(b.getRequested() + 1);
            String st = up(r.getStatus());
            if (st.equals("ALLOCATED")) {
                b.setApproved(b.getApproved() + 1);
            } else if (st.equals("REVIEWED")) {
                b.setInReview(b.getInReview() + 1);
            } else if (st.equals("CANCELLED")) {
                b.setRejected(b.getRejected() + 1);
            }
        }
        for (RmAllocationGroupDto.PositionBucket b : buckets.values()) {
            b.setRemaining(Math.max(0, b.getRequested() - b.getApproved() - b.getRejected()));
        }

        // Giỏ thẻ ứng viên: các yêu cầu con đang REVIEWED (đã có người, chờ RM quyết định).
        List<RmAllocationGroupDto.Candidate> cards = new ArrayList<>();
        for (AllocationRequest r : group) {
            if (!up(r.getStatus()).equals("REVIEWED") || r.getRequestedStaff() == null) {
                continue;
            }
            Staff s = r.getRequestedStaff();
            CandidateWorkloadDto w = workloadOf(s, r);
            cards.add(RmAllocationGroupDto.Candidate.builder()
                    .requestId(r.getId())
                    .staffId(s.getStaffId())
                    .fullName(s.getFullName())
                    .employeeCode(s.getEmployeeCode())
                    .teamName(s.getTeam() != null ? s.getTeam().getTeamName() : null)
                    .sentByTlName(r.getReviewedByTl() != null ? r.getReviewedByTl().getFullName() : null)
                    .jobPositionName(r.getJobPosition() != null ? r.getJobPosition().getName() : null)
                    .jobLevelName(r.getJobLevel() != null ? r.getJobLevel().getName() : null)
                    .projectName(r.getProject() != null ? r.getProject().getProjectName() : null)
                    .taskTitle(r.getTask() != null ? r.getTask().getTitle() : null)
                    .startDate(r.getStartDate())
                    .endDate(r.getEndDate())
                    .usedPercent(w.getUsedPercent())
                    .projectedPercent(w.getProjectedPercent())
                    .available(w.isAvailable())
                    .hardBlocked(w.isHardBlocked())
                    .blockReason(w.getBlockReason())
                    .status(r.getStatus())
                    .build());
        }

        return RmAllocationGroupDto.builder()
                .groupId(anchor.getGroupId())
                .projectId(anchor.getProject() != null ? anchor.getProject().getProjectId() : null)
                .projectName(anchor.getProject() != null ? anchor.getProject().getProjectName() : null)
                .requestedByName(anchor.getRequestedByPm() != null ? anchor.getRequestedByPm().getFullName() : null)
                .createdAt(anchor.getCreatedAt())
                .anchor(toDto(anchor))
                .positions(new ArrayList<>(buckets.values()))
                .candidates(cards)
                .build();
    }

    /**
     * A.6/B.39 — Phòng ban phù hợp với Vị trí của yêu cầu + tải hiện tại của nhân
     * sự trong đó (trong khoảng thời gian yêu cầu). RM xem để biết có nên duyệt/từ
     * chối: team có tồn tại không, còn ai rảnh không.
     */
    public MatchingTeamDto rmMatchingTeam(Long id) {
        AllocationRequest ar = getActive(id);
        JobPosition jp = ar.getJobPosition();
        List<MatchingTeamDto.Team> teams = new ArrayList<>();
        if (jp != null) {
            for (Department d : teamRepo.findByJobPosition_JobPositionIdAndDeletedFalse(jp.getJobPositionId())) {
                Staff lead = d.getTeamLead();
                List<Staff> members = lead != null
                        ? staffRepo.findStaffCandidatesByTeamLead(lead.getStaffId())
                        : new ArrayList<>();
                List<MatchingTeamDto.Member> ms = new ArrayList<>();
                int avail = 0;
                for (Staff s : members) {
                    EffortCalculationService.CapacityCheck cap = effortCalc.checkCapacity(
                            s.getStaffId(), ar.getStartDate(), ar.getEndDate(), ar.getEffortPercent());
                    boolean ok = !cap.overCapacity();
                    if (ok) {
                        avail++;
                    }
                    ms.add(MatchingTeamDto.Member.builder()
                            .staffId(s.getStaffId())
                            .fullName(s.getFullName())
                            .employeeCode(s.getEmployeeCode())
                            .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                            .usedPercent(display(cap.peakPercent()))
                            .available(ok)
                            .build());
                }
                teams.add(MatchingTeamDto.Team.builder()
                        .teamId(d.getTeamId())
                        .teamName(d.getTeamName())
                        .teamLeadName(lead != null ? lead.getFullName() : null)
                        .memberCount(members.size())
                        .availableCount(avail)
                        .members(ms)
                        .build());
            }
        }
        return MatchingTeamDto.builder()
                .jobPositionId(jp != null ? jp.getJobPositionId() : null)
                .jobPositionName(jp != null ? jp.getName() : null)
                .jobLevelId(ar.getJobLevel() != null ? ar.getJobLevel().getJobLevelId() : null)
                .jobLevelName(ar.getJobLevel() != null ? ar.getJobLevel().getName() : null)
                .teams(teams)
                .build();
    }

    /**
     * RM TỪ CHỐI ứng viên TL gửi, kèm lý do bắt buộc (REVIEWED → SUBMITTED): trả
     * yêu cầu về hàng đợi của TL để chọn người khác. TL cần biết chính xác vì
     * sao bị từ chối để không lặp lại lựa chọn sai.
     */
    @Transactional
    public AllocationRequestDto declineCandidate(Long id, RejectAllocationReq req) {
        AllocationRequest ar = getActive(id);
        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ từ chối được yêu cầu TL đã gửi ứng viên (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        String reason = (req != null && req.getReason() != null && !req.getReason().isBlank())
                ? req.getReason().trim() : null;
        if (reason == null) {
            throw new AppException("Cần nêu lý do khi từ chối ứng viên", HttpStatus.BAD_REQUEST);
        }
        String rejected = ar.getRequestedStaff() != null ? ar.getRequestedStaff().getFullName() : "ứng viên";

        ar.setReviewNote("RM từ chối " + rejected + ": " + reason);
        ar.setRequestedStaff(null); // trả về hàng đợi, TL chọn lại
        ar.setStatus("SUBMITTED");
        AllocationRequest saved = reqRepo.save(ar);
        // QĐ-3: lưu LỊCH SỬ từ chối vào audit_log (ai/khi nào có sẵn ở audit) — thêm
        // tên ứng viên bị từ chối + lý do vào new_json để TL truy được đầy đủ.
        String detailJson = "{\"status\":\"SUBMITTED\",\"rejectedCandidate\":\""
                + jsonEscape(rejected) + "\",\"reason\":\"" + jsonEscape(reason) + "\"}";
        auditEntity(saved, "RM_DECLINE_CANDIDATE", statusJson("REVIEWED"), detailJson);
        return toDto(saved);
    }

    // ── helpers ─────────────────────────────────────────────────────────

    /** Đổi danh sách id kỹ năng thành entity; id không tồn tại thì bỏ qua. */
    private Set<SkillSet> resolveSkills(List<Integer> ids) {
        Set<SkillSet> out = new HashSet<>();
        if (ids != null) {
            for (Integer sid : ids) {
                if (sid != null) {
                    skillsetRepo.findById(sid).ifPresent(out::add);
                }
            }
        }
        return out;
    }

    /**
     * Như {@link #resolveSkills} nhưng CHẶT: mọi id phải tồn tại, gặp id lạ thì ném
     * 400 thay vì bỏ qua âm thầm. Dùng khi tạo/sửa yêu cầu — kỹ năng bắt buộc là dữ
     * liệu nghiệp vụ, gửi id sai (client gọi API tay) phải bị từ chối chứ không được
     * lặng lẽ lưu một yêu cầu thiếu kỹ năng so với điều PM khai.
     */
    private Set<SkillSet> resolveSkillsStrict(List<Integer> ids) {
        Set<SkillSet> out = new HashSet<>();
        if (ids != null) {
            for (Integer sid : ids) {
                if (sid != null) {
                    SkillSet sk = skillsetRepo.findById(sid).orElseThrow(() ->
                            new AppException("Kỹ năng bắt buộc không tồn tại (id " + sid + ")", HttpStatus.BAD_REQUEST));
                    out.add(sk);
                }
            }
        }
        return out;
    }

    /**
     * TỰ ĐỊNH TUYẾN Team Lead theo Vị trí công việc của yêu cầu (thay cơ chế PM chỉ
     * định TL). Tìm phòng ban có {@code jobPosition} khớp; nếu ĐÚNG MỘT phòng ban có
     * teamLead thì trả về TL đó (để hiển thị "TL được định tuyến" ngay và lọc hộp
     * thư TL đúng người). Nếu chưa có phòng ban khớp, hoặc nhiều phòng ban cùng phụ
     * trách vị trí này, trả về null — findForTl vẫn đưa yêu cầu tới đúng các TL có
     * phòng ban khớp vị trí.
     */
    private Staff routeTeamLead(JobPosition jobPosition) {
        if (jobPosition == null) {
            return null;
        }
        List<Staff> leads = teamRepo
                .findByJobPosition_JobPositionIdAndDeletedFalse(jobPosition.getJobPositionId())
                .stream()
                .map(Department::getTeamLead)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        return leads.size() == 1 ? leads.get(0) : null;
    }

    /**
     * TL đang đăng nhập có quyền xử lý yêu cầu này không. Sau khi bỏ cơ chế PM chỉ
     * định TL, quyền được suy theo VỊ TRÍ: TL hợp lệ nếu (a) đã là người xử lý yêu
     * cầu (reviewedByTl = chính mình), HOẶC (b) phụ trách một phòng ban có vị trí
     * trùng với vị trí yêu cầu. Yêu cầu chưa có vị trí (dữ liệu cũ) chỉ cho TL đã
     * gắn ở reviewedByTl xử lý.
     */
    private void requireAssignedTl(AllocationRequest ar, Staff tl) {
        if (ar.getReviewedByTl() != null
                && ar.getReviewedByTl().getStaffId().equals(tl.getStaffId())) {
            return;
        }
        boolean routedToMe = ar.getJobPosition() != null
                && teamRepo.existsByTeamLead_StaffIdAndJobPosition_JobPositionIdAndDeletedFalse(
                        tl.getStaffId(), ar.getJobPosition().getJobPositionId());
        if (!routedToMe) {
            throw new AppException(
                    "Yêu cầu này không được định tuyến tới team bạn phụ trách (theo Vị trí công việc).",
                    HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Khoảng thời gian của yêu cầu phải nằm TRONG timeline đã lên sẵn: cửa sổ của
     * task nếu yêu cầu gắn với task, ngược lại là cửa sổ của dự án. Cột ngày trong
     * DB đều NULLable nên chỉ so sánh với các mốc thực sự có giá trị.
     */
    private void validateWindow(LocalDate s, LocalDate e, Project project, Task task) {
        if (task != null && (task.getStartDate() != null || task.getDueDate() != null)) {
            checkInside(s, e, task.getStartDate(), task.getDueDate(), "task \"" + task.getTitle() + "\"");
        } else if (project != null) {
            checkInside(s, e, project.getStartDate(), project.getEndDate(),
                    "dự án \"" + project.getProjectName() + "\"");
        }
    }

    private void checkInside(LocalDate s, LocalDate e, LocalDate lo, LocalDate hi, String what) {
        if (lo != null && s.isBefore(lo)) {
            throw new AppException("Ngày bắt đầu (" + s + ") sớm hơn ngày bắt đầu của " + what
                    + " (" + lo + "). Yêu cầu nguồn lực phải nằm trong thời gian đã lên kế hoạch.",
                    HttpStatus.BAD_REQUEST);
        }
        if (hi != null && e.isAfter(hi)) {
            throw new AppException("Ngày kết thúc (" + e + ") muộn hơn ngày kết thúc của " + what
                    + " (" + hi + "). Yêu cầu nguồn lực phải nằm trong thời gian đã lên kế hoạch.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Tải của 1 nhân sự trong khoảng thời gian của yêu cầu `ar`. Con số công suất
     * lấy nguyên từ {@link EffortCalculationService#checkCapacity} — cùng nguồn với
     * capacityWarning() nên hiển thị luôn khớp với cảnh báo BE trả về.
     *
     * <p>Danh sách busyItems bên dưới chỉ là DỮ LIỆU HIỂN THỊ ("người này đang bận ở
     * đâu"): allocation chính thức và các yêu cầu đang "giữ chỗ" người này (TL đã gửi,
     * PM chưa duyệt). Không cộng dồn phần trăm từ danh sách này — đỉnh tải theo ngày
     * mới là căn cứ ra quyết định.
     */
    private CandidateWorkloadDto workloadOf(Staff s, AllocationRequest ar) {
        EffortCalculationService.CapacityCheck cap = effortCalc.checkCapacity(
                s.getStaffId(), ar.getStartDate(), ar.getEndDate(), ar.getEffortPercent());

        List<CandidateWorkloadDto.BusyItem> busy = new ArrayList<>();
        boolean sameProjectOverlap = false;

        for (Allocation a : activeAllocationsOf(s.getStaffId())) {
            if (!overlaps(a.getStartDate(), a.getEndDate(), ar.getStartDate(), ar.getEndDate())) {
                continue;
            }
            BigDecimal p = a.getAllocationPercent() != null ? a.getAllocationPercent() : BigDecimal.ZERO;
            if (a.getProject() != null && ar.getProject() != null
                    && a.getProject().getProjectId().equals(ar.getProject().getProjectId())) {
                sameProjectOverlap = true;
            }
            busy.add(CandidateWorkloadDto.BusyItem.builder()
                    .kind("ALLOCATION")
                    .projectId(a.getProject() != null ? a.getProject().getProjectId() : null)
                    .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                    .effortPercent(p)
                    .startDate(a.getStartDate())
                    .endDate(a.getEndDate())
                    .status(a.getStatus())
                    .build());
        }

        // Yêu cầu khác đang chờ PM duyệt cũng đang "giữ chỗ" người này.
        for (AllocationRequest o : reqRepo.findByRequestedStaff_StaffIdAndDeletedFalse(s.getStaffId())) {
            if (o.getId().equals(ar.getId()) || !up(o.getStatus()).equals("REVIEWED")) {
                continue;
            }
            if (!overlaps(o.getStartDate(), o.getEndDate(), ar.getStartDate(), ar.getEndDate())) {
                continue;
            }
            // Cùng dự án + trùng thời gian cũng là chặn cứng, y như allocation đã có:
            // resolveCandidate() sẽ từ chối. Không đánh dấu ở đây thì bảng ứng viên
            // báo "còn đủ công suất" rồi bấm gửi mới hiện lỗi — người dùng không hiểu
            // vì sao màn hình tự mâu thuẫn với chính nó.
            if (o.getProject() != null && ar.getProject() != null
                    && o.getProject().getProjectId().equals(ar.getProject().getProjectId())) {
                sameProjectOverlap = true;
            }
            busy.add(CandidateWorkloadDto.BusyItem.builder()
                    .kind("PENDING_REQUEST")
                    .projectId(o.getProject() != null ? o.getProject().getProjectId() : null)
                    .projectName(o.getProject() != null ? o.getProject().getProjectName() : null)
                    .effortPercent(o.getEffortPercent())
                    .startDate(o.getStartDate())
                    .endDate(o.getEndDate())
                    .status(o.getStatus())
                    .build());
        }

        // Hai mức khác nhau về BẢN CHẤT, trước đây bị gộp làm một:
        //  - HARD: trùng phân bổ trong chính dự án này → PM duyệt sẽ bị chặn bởi
        //    kiểm tra trùng phân bổ, nên chọn cũng vô ích ⇒ khoá hẳn.
        //  - SOFT: đỉnh tải vượt trần ⇒ VẪN cho chọn, chỉ cảnh báo là sẽ sinh xung đột
        //    over-allocation (GBR-01) để RM/Director xử lý.
        String block = null;
        if (sameProjectOverlap) {
            block = "Đã có phân bổ / yêu cầu đang chờ duyệt trùng thời gian trong chính dự án này";
        } else if (cap.overCapacity()) {
            block = "Đang dùng " + strip(display(cap.peakPercent())) + "%, cộng "
                    + strip(display(cap.requestPercent())) + "% sẽ vượt "
                    + strip(effortCalc.overAllocationThreshold()) + "% "
                    + "— chọn người này sẽ tạo xung đột phân bổ cần RM/Director xử lý";
        }

        // Điều kiện CỨNG (vị trí/kỹ năng/cấp bậc) — tách riêng khỏi công suất để FE
        // hiển thị "Kỹ năng: đạt/thiếu", "Cấp bậc: đạt" và khoá người không đủ.
        boolean positionMatch = ar.getJobPosition() == null
                || (s.getJobPosition() != null
                    && ar.getJobPosition().getJobPositionId().equals(s.getJobPosition().getJobPositionId()));
        List<String> missingSkills = new ArrayList<>();
        if (ar.getRequiredSkills() != null && !ar.getRequiredSkills().isEmpty()) {
            Set<Integer> have = s.getSkills() == null ? Set.of()
                    : s.getSkills().stream().map(SkillSet::getSkillsetId).collect(Collectors.toSet());
            missingSkills = ar.getRequiredSkills().stream()
                    .filter(rs -> !have.contains(rs.getSkillsetId()))
                    .map(SkillSet::getName)
                    .collect(Collectors.toList());
        }
        boolean skillMatch = missingSkills.isEmpty();
        boolean levelMatch = true;
        boolean levelExceeds = false;
        if (ar.getJobLevel() != null) {
            if (s.getJobLevel() == null) {
                levelMatch = false;
            } else {
                int candRank = s.getJobLevel().getSortOrder();
                int needRank = ar.getJobLevel().getSortOrder();
                levelMatch = candRank >= needRank; // chính sách "cấp bậc tối thiểu" (giữ nguyên)
                levelExceeds = candRank > needRank; // cao hơn yêu cầu — chỉ để hiển thị
            }
        }
        // Lý do không đủ điều kiện dùng chung eligibilityError() để câu chữ khớp
        // với thông báo BE ném ra khi TL cố gửi người không hợp lệ.
        String eligibilityReason = eligibilityError(s, ar);

        return CandidateWorkloadDto.builder()
                .hardBlocked(sameProjectOverlap)
                .staffId(s.getStaffId())
                .fullName(s.getFullName())
                .employeeCode(s.getEmployeeCode())
                .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                .usedPercent(display(cap.peakPercent()))
                .requestPercent(display(cap.requestPercent()))
                .remainingPercent(display(cap.remainingPercent()))
                .projectedPercent(display(cap.totalPercent()))
                .available(block == null)
                .blockReason(block)
                .eligible(eligibilityReason == null)
                .eligibilityReason(eligibilityReason)
                .positionMatch(positionMatch)
                .skillMatch(skillMatch)
                .missingSkillNames(missingSkills)
                .levelMatch(levelMatch)
                .levelExceeds(levelExceeds)
                .busyItems(busy)
                .build();
    }

    /** Allocation đang tính vào công suất của 1 nhân sự (Confirmed/Active, chưa xoá). */
    private List<Allocation> activeAllocationsOf(Integer staffId) {
        return assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .filter(a -> a.getStatus() != null && ACTIVE_ALLOCATION.contains(a.getStatus().toLowerCase()))
                .collect(Collectors.toList());
    }

    /** 2 khoảng ngày có giao nhau không (bao gồm 2 đầu mút). */
    private boolean overlaps(LocalDate aStart, LocalDate aEnd, LocalDate bStart, LocalDate bEnd) {
        if (aStart == null || aEnd == null || bStart == null || bEnd == null) return false;
        return !aStart.isAfter(bEnd) && !bStart.isAfter(aEnd);
    }

    /**
     * Vượt trần công suất KHÔNG còn bị chặn (đổi hành vi theo yêu cầu nghiệp vụ
     * 2026-07): TL/PM vẫn chọn/duyệt được người đã kín lịch, hệ thống chỉ CẢNH BÁO
     * rồi để {@code ConflictService.checkAndCreateConflictCase} sinh xung đột
     * over-allocation cho RM/Director xử lý (GBR-01).
     *
     * <p>Con số trong câu cảnh báo lấy nguyên từ
     * {@link EffortCalculationService#checkCapacity} — ĐỈNH tải theo ngày trong khoảng
     * yêu cầu, không phải tổng cộng dồn allocationPercent như trước.
     *
     * @return câu cảnh báo, hoặc null nếu còn đủ công suất.
     */
    private String capacityWarning(Staff candidate, AllocationRequest ar) {
        EffortCalculationService.CapacityCheck cap = effortCalc.checkCapacity(
                candidate.getStaffId(), ar.getStartDate(), ar.getEndDate(), ar.getEffortPercent());
        if (!cap.overCapacity()) {
            return null;
        }
        return OVER_CAPACITY_TAG + " " + candidate.getFullName() + " đã dùng "
                + strip(display(cap.peakPercent())) + "% trong khoảng thời gian này; cộng "
                + strip(display(cap.requestPercent())) + "% thành " + strip(display(cap.totalPercent()))
                + "% (vượt " + strip(effortCalc.overAllocationThreshold())
                + "%) — sẽ sinh xung đột phân bổ cần RM/Director xử lý.";
    }

    /** Ghép cảnh báo công suất vào đầu ghi chú để PM đọc được ngay trên màn duyệt. */
    private String withWarning(String warning, String note) {
        String clean = note != null ? note.trim() : "";
        if (warning == null) {
            return clean.isEmpty() ? null : clean;
        }
        return clean.isEmpty() ? warning : warning + " " + clean;
    }

    private String strip(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }

    /** Làm tròn cho tầng hiển thị — dùng đúng quy tắc của EffortCalculationService. */
    private BigDecimal display(BigDecimal v) {
        return effortCalc.forDisplay(v);
    }

    private void requireOwnerPm(AllocationRequest ar) {
        Integer me = currentUser.getStaff().getStaffId();
        if (ar.getRequestedByPm() == null || !me.equals(ar.getRequestedByPm().getStaffId())) {
            throw new AppException("Chỉ PM tạo yêu cầu mới được thao tác trên yêu cầu này", HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Ghi audit: ai làm gì, lúc nào, giá trị cũ → mới (dùng bảng audit_log sẵn có).
     * Caller tự dựng JSON bằng {@link #statusJson} (đổi trạng thái) hoặc
     * {@link #candidateJson} (đổi ứng viên) cho đúng chk_audit_old_json /
     * chk_audit_new_json, thống nhất với các service khác (LeaveRequest, SkillRequest...).
     * AuditService.log chạy REQUIRES_NEW nên nếu ghi log hỏng thì chỉ transaction của nó
     * rollback — catch ở đây mới thực sự bảo vệ được nghiệp vụ chính.
     */
    private void auditEntity(AllocationRequest ar, String action, String oldJson, String newJson) {
        try {
            auditService.log(currentUser.getAccount(), "AllocationRequest", ar.getId(),
                    action, oldJson, newJson);
        } catch (RuntimeException e) {
            // Ghi log thất bại không được làm hỏng nghiệp vụ chính, nhưng phải thấy được.
            log.warn("Không ghi được audit_log cho AllocationRequest {} ({}): {}",
                    ar.getId(), action, e.getMessage());
        }
    }

    private String candidateJson(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return "{\"candidate\":\"" + fullName.trim().replace("\"", "'") + "\"}";
    }

    /** Escape chuỗi để nhúng an toàn vào JSON audit (backslash + double-quote). */
    private String jsonEscape(String v) {
        if (v == null) {
            return "";
        }
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** null/blank → null; ngược lại bọc thành JSON object hợp lệ với ISJSON(). */
    private String statusJson(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return "{\"status\":\"" + status.trim() + "\"}";
    }

    private String up(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }

    /** Nhãn tiếng Việt của trạng thái, dùng trong thông báo lỗi cho TL/PM. */
    private String label(String status) {
        return switch (up(status)) {
            case "PENDING"    -> "Chờ RM duyệt";
            case "SUBMITTED"  -> "Đang mở cho TL";
            case "REVIEWED"   -> "Chờ RM quyết định";
            case "ALLOCATED"  -> "Đã phân bổ";
            case "CONFLICTED" -> "Xung đột";
            case "CANCELLED"  -> "Đã huỷ";
            case "FULFILLED"  -> "Hoàn tất";
            default           -> status;
        };
    }

    private boolean isOpen(String s) {
        String u = up(s);
        return u.equals("SUBMITTED") || u.equals("PENDING") || u.equals("REVIEWED");
    }

    private AllocationRequest getActive(Long id) {
        return reqRepo.findById(id).filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu nguồn lực", HttpStatus.NOT_FOUND));
    }

    /** Milestone tuỳ chọn — phải thuộc đúng dự án của yêu cầu (null nếu không gửi). */
    private ProjectMilestone resolveMilestone(Long milestoneId, Long projectId) {
        if (milestoneId == null) {
            return null;
        }
        ProjectMilestone m = milestoneRepo.findById(milestoneId)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy cột mốc", HttpStatus.NOT_FOUND));
        if (m.getProject() == null || !m.getProject().getProjectId().equals(projectId)) {
            throw new AppException("Cột mốc được chọn không thuộc dự án này", HttpStatus.BAD_REQUEST);
        }
        return m;
    }

    /** Scope item tuỳ chọn — phải thuộc đúng dự án của yêu cầu (null nếu không gửi). */
    private ProjectScope resolveScope(Long scopeId, Long projectId) {
        if (scopeId == null) {
            return null;
        }
        ProjectScope s = scopeRepo.findById(scopeId)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy hạng mục phạm vi", HttpStatus.NOT_FOUND));
        if (s.getProject() == null || !s.getProject().getProjectId().equals(projectId)) {
            throw new AppException("Hạng mục phạm vi được chọn không thuộc dự án này", HttpStatus.BAD_REQUEST);
        }
        return s;
    }

    private AllocationRequestDto toDto(AllocationRequest a) {
        return AllocationRequestDto.builder()
                .id(a.getId())
                .projectId(a.getProject() != null ? a.getProject().getProjectId() : null)
                .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                .taskId(a.getTask() != null ? a.getTask().getTaskId() : null)
                .taskTitle(a.getTask() != null ? a.getTask().getTitle() : null)
                .plannedHours(effortCalc.plannedHoursOf(
                        a.getEffortPercent(), a.getStartDate(), a.getEndDate()))
                // Timeline để TL/PM đối chiếu ngay trên màn hình yêu cầu.
                .projectStartDate(a.getProject() != null ? a.getProject().getStartDate() : null)
                .projectEndDate(a.getProject() != null ? a.getProject().getEndDate() : null)
                .taskStartDate(a.getTask() != null ? a.getTask().getStartDate() : null)
                .taskDueDate(a.getTask() != null ? a.getTask().getDueDate() : null)
                .milestoneId(a.getMilestone() != null ? a.getMilestone().getMilestoneId() : null)
                .milestoneName(a.getMilestone() != null ? a.getMilestone().getName() : null)
                .scopeId(a.getScope() != null ? a.getScope().getScopeId() : null)
                .scopeName(a.getScope() != null ? a.getScope().getDescription() : null)
                .requestedByName(a.getRequestedByPm() != null ? a.getRequestedByPm().getFullName() : null)
                .requestedStaffId(a.getRequestedStaff() != null ? a.getRequestedStaff().getStaffId() : null)
                .requestedStaffName(a.getRequestedStaff() != null ? a.getRequestedStaff().getFullName() : null)
                .reviewedByTlName(a.getReviewedByTl() != null ? a.getReviewedByTl().getFullName() : null)
                .jobPositionId(a.getJobPosition() != null ? a.getJobPosition().getJobPositionId() : null)
                .jobPositionName(a.getJobPosition() != null ? a.getJobPosition().getName() : null)
                .jobLevelId(a.getJobLevel() != null ? a.getJobLevel().getJobLevelId() : null)
                .jobLevelName(a.getJobLevel() != null ? a.getJobLevel().getName() : null)
                .requiredSkillIds(a.getRequiredSkills() != null
                        ? a.getRequiredSkills().stream().map(SkillSet::getSkillsetId).collect(Collectors.toList())
                        : List.of())
                .requiredSkillNames(a.getRequiredSkills() != null
                        ? a.getRequiredSkills().stream().map(SkillSet::getName).collect(Collectors.toList())
                        : List.of())
                .quantity(a.getQuantity())
                .effortPercent(a.getEffortPercent())
                .startDate(a.getStartDate())
                .endDate(a.getEndDate())
                .status(a.getStatus())
                .requestNote(a.getRequestNote())
                .reviewNote(a.getReviewNote())
                .conflictId(a.getConflictId())
                .groupId(a.getGroupId())
                .positionNo(a.getPositionNo())
                .createdAt(a.getCreatedAt())
                .build();
    }
}