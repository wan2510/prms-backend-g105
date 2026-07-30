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
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.TeamLeadOptionDto;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * SCR-47/48/49 — Allocation Request (BF-04).
 *
 * Vòng đời (khớp chk_ar_status, KHÔNG đổi schema):
 *   SUBMITTED  — PM tạo yêu cầu. 1 yêu cầu N người => tách thành N dòng, mỗi dòng 1 người.
 *   REVIEWED   — TL đã gửi 1 ứng viên (role STAFF, trong team TL) cho PM duyệt.
 *   ALLOCATED  — PM duyệt => sinh 1 dòng `allocation` (CONFIRMED) cho ứng viên.
 *   CONFLICTED — TL báo không đáp ứng được nhân sự.
 *   CANCELLED  — PM huỷ yêu cầu khi còn mở.
 *   FULFILLED  — yêu cầu đã hoàn tất (đóng bởi luồng task/timesheet, không set ở đây).
 *
 * PM từ chối ứng viên (reject) => quay lại SUBMITTED để TL chọn người khác;
 * không dùng trạng thái mới nên không phải sửa CHECK constraint.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AllocationRequestService {

    /** Trần công suất 1 nhân sự tại 1 thời điểm (%). */
    private static final BigDecimal MAX_CAPACITY = new BigDecimal("100");

    /** Dấu nhận biết cảnh báo vượt công suất trong review_note (tránh ghi lặp). */
    private static final String OVER_CAPACITY_TAG = "[Vượt công suất]";

    /** Trạng thái allocation được tính vào công suất đang dùng. */
    private static final Set<String> ACTIVE_ALLOCATION = Set.of("confirmed", "active");

    private final AllocationRequestRepository reqRepo;
    private final ProjectRepository projectRepo;
    private final TaskRepository taskRepo;
    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    private final CurrentUserService currentUser;
    private final ConflictService conflictService;
    private final AuditService auditService;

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

        // Khoảng thời gian của yêu cầu phải NẰM TRONG timeline đã lên sẵn: cửa sổ của
        // task nếu yêu cầu gắn với task, ngược lại là cửa sổ của dự án. Chặn cứng ở đây
        // để TL không bao giờ nhận được một yêu cầu lệch timeline.
        validateWindow(req.getStartDate(), req.getEndDate(), project, task);

        Set<Skillset> defaultSkills = resolveSkills(req.getSkillIds());
        StaffMember defaultTl = resolveTeamLead(req.getAssignedTlStaffId());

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

        // 1 dòng cần N người => tách thành N AllocationRequest (mỗi cái 1 người) để
        // TL gán từng người và PM duyệt từng request. Không cần lưu List/đổi schema.
        AllocationRequest first = null;
        for (CreateAllocationRequestReq.PositionLine line : lines) {
            JobPosition jobPosition = line.getJobPositionId() != null
                    ? jobPositionRepo.findById(line.getJobPositionId()).orElse(null) : null;
            JobLevel jobLevel = line.getJobLevelId() != null
                    ? jobLevelRepo.findById(line.getJobLevelId()).orElse(null) : null;
            Set<Skillset> skillPool = (line.getSkillIds() != null && !line.getSkillIds().isEmpty())
                    ? resolveSkills(line.getSkillIds()) : defaultSkills;
            StaffMember tl = line.getAssignedTlStaffId() != null
                    ? resolveTeamLead(line.getAssignedTlStaffId()) : defaultTl;

            BigDecimal effort = line.getEffortPercent() != null
                    ? line.getEffortPercent() : req.getEffortPercent();
            // chk_ar_effort: 0 < effort_percent <= 100. Chặn ở tầng nghiệp vụ để trả lỗi
            // tiếng Việt thay vì để DB ném constraint violation.
            if (effort == null || effort.compareTo(BigDecimal.ZERO) <= 0
                    || effort.compareTo(MAX_CAPACITY) > 0) {
                throw new AppException("Effort mỗi người phải trong khoảng 1–100%", HttpStatus.BAD_REQUEST);
            }

            int qty = (line.getQuantity() == null || line.getQuantity() < 1) ? 1 : line.getQuantity();
            for (int i = 0; i < qty; i++) {
                AllocationRequest ar = AllocationRequest.builder()
                        .project(project)
                        .requestedByPm(currentUser.getStaff())
                        .task(task)
                        .reviewedByTl(tl) // TL phụ trách: chỉ TL này thấy & chọn người
                        .jobPosition(jobPosition)
                        .jobLevel(jobLevel)
                        .requiredSkills(new HashSet<>(skillPool))
                        .quantity(1)
                        .effortPercent(effort)
                        .startDate(req.getStartDate())
                        .endDate(req.getEndDate())
                        .requestNote(req.getRequestNote())
                        .status("SUBMITTED")
                        .deleted(false)
                        .build();
                AllocationRequest saved = reqRepo.save(ar);
                audit(saved, "CREATE", null, "SUBMITTED");
                if (first == null) {
                    first = saved;
                }
            }
        }
        if (first == null) {
            throw new AppException("Yêu cầu phải có ít nhất 1 vị trí nhân sự", HttpStatus.BAD_REQUEST);
        }
        return toDto(first);
    }

    /** Danh sách TL để PM chọn "TL phụ trách" khi tạo yêu cầu (SCR-49). */
    public List<TeamLeadOptionDto> teamLeadOptions() {
        return staffRepo.findAllTeamLeads().stream()
                .map(tl -> TeamLeadOptionDto.builder()
                        .staffId(tl.getStaffId())
                        .fullName(tl.getFullName())
                        .jobPositionName(tl.getJobPosition() != null ? tl.getJobPosition().getName() : null)
                        .staffCount(staffRepo.findStaffCandidatesByTeamLead(tl.getStaffId()).size())
                        .build())
                .collect(Collectors.toList());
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
        // chk_ar_effort: 0 < effort_percent <= 100 — cùng rule với create().
        BigDecimal effort = req.getEffortPercent();
        if (effort == null || effort.compareTo(BigDecimal.ZERO) <= 0
                || effort.compareTo(MAX_CAPACITY) > 0) {
            throw new AppException("Effort mỗi người phải trong khoảng 1–100%", HttpStatus.BAD_REQUEST);
        }

        Task task = req.getTaskId() != null ? taskRepo.findById(req.getTaskId()).orElse(null) : null;
        if (task != null && task.getProject() != null
                && !task.getProject().getProjectId().equals(ar.getProject().getProjectId())) {
            throw new AppException("Task được chọn không thuộc dự án này", HttpStatus.BAD_REQUEST);
        }
        // Khoảng thời gian mới vẫn phải nằm trong timeline task/dự án — như lúc tạo.
        validateWindow(req.getStartDate(), req.getEndDate(), ar.getProject(), task);

        ar.setTask(task);
        ar.setReviewedByTl(resolveTeamLead(req.getAssignedTlStaffId()));
        ar.setJobPosition(req.getJobPositionId() != null
                ? jobPositionRepo.findById(req.getJobPositionId()).orElse(null) : null);
        ar.setJobLevel(req.getJobLevelId() != null
                ? jobLevelRepo.findById(req.getJobLevelId()).orElse(null) : null);
        ar.setRequiredSkills(new HashSet<>(resolveSkills(req.getSkillIds())));
        ar.setEffortPercent(effort);
        ar.setStartDate(req.getStartDate());
        ar.setEndDate(req.getEndDate());
        ar.setRequestNote(req.getRequestNote());

        AllocationRequest saved = reqRepo.save(ar);
        audit(saved, "UPDATE", st, st);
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
        audit(saved, "CANCEL", old, "CANCELLED");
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
        StaffMember tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);
        return staffRepo.findStaffCandidatesByTeamLead(tl.getStaffId()).stream()
                .map(s -> workloadOf(s, ar))
                .collect(Collectors.toList());
    }

    /**
     * PM xem tải của ứng viên TL đã gửi, trước khi bấm duyệt. Trả về danh sách 1
     * phần tử để dùng chung component hiển thị với màn TL.
     */
    public List<CandidateWorkloadDto> candidateWorkloadForPm(Long id) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);
        StaffMember candidate = ar.getRequestedStaff();
        if (candidate == null) {
            return List.of();
        }
        return List.of(workloadOf(candidate, ar));
    }

    /**
     * TL GỬI ứng viên cho PM (SCR-48): chọn 1 nhân sự role STAFF trong team →
     * đặt yêu cầu REVIEWED (chờ PM duyệt). CHƯA sinh allocation — allocation chỉ
     * sinh khi PM duyệt (approve). Chỉ gửi được khi yêu cầu đang SUBMITTED/PENDING.
     */
    @Transactional
    public AllocationRequestDto confirm(Long id, ConfirmAllocationReq req) {
        StaffMember tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        // Chỉ TL được PM chỉ định mới chọn được người cho yêu cầu này.
        requireAssignedTl(ar, tl);
        String st = up(ar.getStatus());
        if (!st.equals("SUBMITTED") && !st.equals("PENDING")) {
            throw new AppException(
                    "Chỉ gửi được ứng viên cho yêu cầu đang chờ xử lý (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        StaffMember candidate = resolveCandidate(ar, tl, req.getCandidateStaffId());

        String old = ar.getStatus();
        ar.setRequestedStaff(candidate);
        ar.setReviewedByTl(tl);
        ar.setReviewNote(withWarning(capacityWarning(candidate, ar), req.getNote()));
        ar.setStatus("REVIEWED"); // TL đã gửi ứng viên, chờ PM duyệt
        AllocationRequest saved = reqRepo.save(ar);
        audit(saved, "SEND_CANDIDATE", old, "REVIEWED");
        return toDto(saved);
    }

    /**
     * TL ĐỔI LẠI ứng viên đã gửi, khi PM chưa duyệt cũng chưa từ chối (REVIEWED).
     * Trước đây TL phải chờ PM bấm Từ chối mới chọn lại được người — chọn nhầm là
     * kẹt. Trạng thái giữ nguyên REVIEWED, chỉ thay người và ghi chú.
     */
    @Transactional
    public AllocationRequestDto changeCandidate(Long id, ConfirmAllocationReq req) {
        StaffMember tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);

        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ đổi được ứng viên khi yêu cầu đang chờ PM duyệt (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }

        StaffMember previous = ar.getRequestedStaff();
        if (previous != null && previous.getStaffId().equals(req.getCandidateStaffId())) {
            throw new AppException("Ứng viên mới trùng với ứng viên đã gửi", HttpStatus.BAD_REQUEST);
        }

        StaffMember candidate = resolveCandidate(ar, tl, req.getCandidateStaffId());

        ar.setRequestedStaff(candidate);
        ar.setReviewedByTl(tl);
        ar.setReviewNote(withWarning(capacityWarning(candidate, ar), req.getNote()));
        AllocationRequest saved = reqRepo.save(ar);
        // Trạng thái không đổi (REVIEWED → REVIEWED) nên audit ghi lại NGƯỜI bị thay,
        // không dùng audit(...) vì hàm đó bọc sẵn giá trị vào khoá "status".
        auditCandidateChange(saved, previous, candidate);
        return toDto(saved);
    }

    /**
     * Kiểm tra chung cho cả gửi ứng viên lần đầu (confirm) và đổi ứng viên
     * (changeCandidate): đúng team, chưa bị gửi cho yêu cầu khác cùng dự án, và
     * còn đủ công suất trong khoảng thời gian của yêu cầu.
     */
    private StaffMember resolveCandidate(AllocationRequest ar, StaffMember tl, Integer candidateStaffId) {
        // Ứng viên phải là nhân sự role STAFF thuộc team TL (loại TL & role khác).
        boolean valid = staffRepo.findStaffCandidatesByTeamLead(tl.getStaffId()).stream()
                .anyMatch(s -> s.getStaffId().equals(candidateStaffId));
        if (!valid) {
            throw new AppException("Ứng viên phải là nhân viên (role STAFF) thuộc team bạn phụ trách",
                    HttpStatus.FORBIDDEN);
        }
        StaffMember candidate = staffRepo.findById(candidateStaffId)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự ứng viên", HttpStatus.NOT_FOUND));

        // Không gửi trùng 1 người cho 2 yêu cầu còn hiệu lực của cùng dự án
        // (1 yêu cầu N người đã tách thành N dòng nên mỗi dòng phải là 1 người khác nhau).
        boolean dupInProject = reqRepo
                .findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(ar.getProject().getProjectId())
                .stream()
                .filter(o -> !o.getId().equals(ar.getId()))
                .filter(o -> o.getRequestedStaff() != null
                        && o.getRequestedStaff().getStaffId().equals(candidate.getStaffId()))
                .anyMatch(o -> {
                    String s = up(o.getStatus());
                    return s.equals("REVIEWED") || s.equals("ALLOCATED") || s.equals("FULFILLED");
                });
        if (dupInProject) {
            throw new AppException(
                    candidate.getFullName() + " đã được gửi/phân bổ cho một yêu cầu khác của dự án này. "
                            + "Hãy chọn nhân sự khác.",
                    HttpStatus.CONFLICT);
        }

        // KHÔNG chặn vượt trần công suất ở đây nữa — chỉ hard block duy nhất còn lại
        // là trùng phân bổ trong cùng dự án (kiểm ở approve()). Cảnh báo công suất do
        // caller lấy qua capacityWarning() và ghi vào reviewNote.
        return candidate;
    }

    // ── PM duyệt / từ chối ứng viên TL gửi ──────────────────────────────

    /**
     * PM DUYỆT ứng viên TL đã gửi (REVIEWED → ALLOCATED): kiểm tra trùng phân bổ
     * và trần công suất, sinh 1 dòng allocation cho ứng viên rồi chạy kiểm tra
     * over-allocation (GBR-01). Chỉ PM tạo yêu cầu mới được duyệt.
     */
    @Transactional
    public AllocationRequestDto approve(Long id) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);
        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ duyệt được yêu cầu TL đã gửi ứng viên (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        StaffMember candidate = ar.getRequestedStaff();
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

        // Sinh 1 dòng allocation (CONFIRMED). Native INSERT vì entity Assignment
        // không map task_id/allocation_request_id.
        Long taskId = ar.getTask() != null ? ar.getTask().getTaskId() : null;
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
        // em.flush() để sumAllocationByStaff thấy dòng vừa INSERT.
        em.flush();
        conflictService.checkAndCreateConflictCase(candidate.getStaffId());

        AllocationRequest saved = reqRepo.save(ar);
        audit(saved, "APPROVE", "REVIEWED", "ALLOCATED");
        return toDto(saved);
    }

    /**
     * PM TỪ CHỐI ứng viên TL gửi (REVIEWED → SUBMITTED): trả yêu cầu về hàng đợi
     * để TL chọn người khác, kèm lý do. Không sinh allocation, không thêm trạng
     * thái mới (giữ nguyên chk_ar_status).
     */
    @Transactional
    public AllocationRequestDto reject(Long id, RejectAllocationReq req) {
        AllocationRequest ar = getActive(id);
        requireOwnerPm(ar);
        String st = up(ar.getStatus());
        if (!st.equals("REVIEWED")) {
            throw new AppException(
                    "Chỉ từ chối được yêu cầu TL đã gửi ứng viên (hiện tại: " + label(st) + ")",
                    HttpStatus.CONFLICT);
        }
        String reason = (req != null && req.getReason() != null && !req.getReason().isBlank())
                ? req.getReason().trim()
                : "PM không chấp nhận ứng viên này";
        String rejected = ar.getRequestedStaff() != null ? ar.getRequestedStaff().getFullName() : "ứng viên";

        ar.setReviewNote("PM từ chối " + rejected + ": " + reason);
        ar.setRequestedStaff(null); // trả về hàng đợi, TL chọn lại
        ar.setStatus("SUBMITTED");
        AllocationRequest saved = reqRepo.save(ar);
        audit(saved, "REJECT", "REVIEWED", "SUBMITTED");
        return toDto(saved);
    }

    @Transactional
    public AllocationRequestDto raiseConflict(Long id, RaiseConflictReq req) {
        StaffMember tl = currentUser.getStaff();
        AllocationRequest ar = getActive(id);
        requireAssignedTl(ar, tl);
        String st = up(ar.getStatus());
        if (!st.equals("SUBMITTED") && !st.equals("PENDING")) {
            throw new AppException("Yêu cầu đã được xử lý (hiện tại: " + label(st) + ")", HttpStatus.CONFLICT);
        }
        ar.setReviewedByTl(tl);
        ar.setReviewNote(req != null ? req.getNote() : null);
        ar.setStatus("CONFLICTED");
        AllocationRequest saved = reqRepo.save(ar);
        audit(saved, "RAISE_CONFLICT", st, "CONFLICTED");
        return toDto(saved);
    }

    // ── helpers ─────────────────────────────────────────────────────────

    /** Đổi danh sách id kỹ năng thành entity; id không tồn tại thì bỏ qua. */
    private Set<Skillset> resolveSkills(List<Integer> ids) {
        Set<Skillset> out = new HashSet<>();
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
     * "TL phụ trách" mà PM chỉ định. null = không chỉ định (mọi TL đều thấy).
     * Id phải thuộc danh sách tài khoản role TEAM_LEAD, tránh gán nhầm nhân sự khác.
     */
    private StaffMember resolveTeamLead(Integer staffId) {
        if (staffId == null) {
            return null;
        }
        return staffRepo.findAllTeamLeads().stream()
                .filter(s -> staffId.equals(s.getStaffId()))
                .findFirst()
                .orElseThrow(() -> new AppException(
                        "TL phụ trách không hợp lệ (nhân sự này không có tài khoản Team Lead)",
                        HttpStatus.BAD_REQUEST));
    }

    /** TL đang đăng nhập có quyền xử lý yêu cầu này không (null = chưa chỉ định → ai cũng được). */
    private void requireAssignedTl(AllocationRequest ar, StaffMember tl) {
        if (ar.getReviewedByTl() != null
                && !ar.getReviewedByTl().getStaffId().equals(tl.getStaffId())) {
            throw new AppException(
                    "Yêu cầu này do TL " + ar.getReviewedByTl().getFullName() + " phụ trách, bạn không xử lý được.",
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
     * Tính tải của 1 nhân sự trong khoảng thời gian của yêu cầu `ar`, dùng ĐÚNG
     * logic của capacityWarning() để con số hiển thị luôn khớp với cảnh báo BE trả.
     * Ngoài allocation chính thức, còn liệt kê các yêu cầu đang "giữ chỗ" người này
     * (TL đã gửi, PM chưa duyệt) — đó chính là nguồn xung đột hay gặp nhất.
     */
    private CandidateWorkloadDto workloadOf(StaffMember s, AllocationRequest ar) {
        BigDecimal effort = ar.getEffortPercent() != null ? ar.getEffortPercent() : BigDecimal.ZERO;

        List<CandidateWorkloadDto.BusyItem> busy = new ArrayList<>();
        BigDecimal used = BigDecimal.ZERO;
        boolean sameProjectOverlap = false;

        for (Assignment a : activeAllocationsOf(s.getStaffId())) {
            if (!overlaps(a.getStartDate(), a.getEndDate(), ar.getStartDate(), ar.getEndDate())) {
                continue;
            }
            BigDecimal p = a.getAllocationPercent() != null ? a.getAllocationPercent() : BigDecimal.ZERO;
            used = used.add(p);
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

        BigDecimal remaining = MAX_CAPACITY.subtract(used);
        if (remaining.compareTo(BigDecimal.ZERO) < 0) {
            remaining = BigDecimal.ZERO;
        }

        // Hai mức khác nhau về BẢN CHẤT, trước đây bị gộp làm một:
        //  - HARD: trùng phân bổ trong chính dự án này → PM duyệt sẽ bị chặn bởi
        //    kiểm tra trùng phân bổ, nên chọn cũng vô ích ⇒ khoá hẳn.
        //  - SOFT: vượt trần 100% ⇒ VẪN cho chọn, chỉ cảnh báo là sẽ sinh xung đột
        //    over-allocation (GBR-01) để RM/Director xử lý.
        boolean overCapacity = used.add(effort).compareTo(MAX_CAPACITY) > 0;
        String block = null;
        if (sameProjectOverlap) {
            block = "Đã có phân bổ trùng thời gian trong chính dự án này";
        } else if (overCapacity) {
            block = "Đang dùng " + strip(used) + "%, cộng " + strip(effort) + "% sẽ vượt 100% "
                    + "— chọn người này sẽ tạo xung đột phân bổ cần RM/Director xử lý";
        }

        return CandidateWorkloadDto.builder()
                .hardBlocked(sameProjectOverlap)
                .staffId(s.getStaffId())
                .fullName(s.getFullName())
                .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                .usedPercent(used)
                .requestPercent(effort)
                .remainingPercent(remaining)
                .available(block == null)
                .blockReason(block)
                .busyItems(busy)
                .build();
    }

    /** Allocation đang tính vào công suất của 1 nhân sự (Confirmed/Active, chưa xoá). */
    private List<Assignment> activeAllocationsOf(Integer staffId) {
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
     * @return câu cảnh báo, hoặc null nếu còn đủ công suất.
     */
    private String capacityWarning(StaffMember candidate, AllocationRequest ar) {
        BigDecimal effort = ar.getEffortPercent() != null ? ar.getEffortPercent() : BigDecimal.ZERO;
        BigDecimal used = activeAllocationsOf(candidate.getStaffId()).stream()
                .filter(a -> overlaps(a.getStartDate(), a.getEndDate(), ar.getStartDate(), ar.getEndDate()))
                .map(a -> a.getAllocationPercent() != null ? a.getAllocationPercent() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = used.add(effort);
        if (total.compareTo(MAX_CAPACITY) <= 0) {
            return null;
        }
        return OVER_CAPACITY_TAG + " " + candidate.getFullName() + " đã dùng " + strip(used)
                + "% trong khoảng thời gian này; cộng " + strip(effort) + "% thành " + strip(total)
                + "% (vượt 100%) — sẽ sinh xung đột phân bổ cần RM/Director xử lý.";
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

    private void requireOwnerPm(AllocationRequest ar) {
        Integer me = currentUser.getStaff().getStaffId();
        if (ar.getRequestedByPm() == null || !me.equals(ar.getRequestedByPm().getStaffId())) {
            throw new AppException("Chỉ PM tạo yêu cầu mới được thao tác trên yêu cầu này", HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Ghi audit: ai làm gì, lúc nào, trạng thái cũ → mới (dùng bảng audit_log sẵn có).
     * Trạng thái được bọc thành JSON {"status":"..."} cho đúng chk_audit_old_json /
     * chk_audit_new_json, thống nhất với các service khác (LeaveRequest, SkillRequest...).
     * AuditService.log chạy REQUIRES_NEW nên nếu ghi log hỏng thì chỉ transaction của nó
     * rollback — catch ở đây mới thực sự bảo vệ được nghiệp vụ chính.
     */
    private void audit(AllocationRequest ar, String action, String oldStatus, String newStatus) {
        try {
            auditService.log(currentUser.getAccount(), "AllocationRequest", ar.getId(),
                    action, statusJson(oldStatus), statusJson(newStatus));
        } catch (RuntimeException e) {
            // Ghi log thất bại không được làm hỏng nghiệp vụ chính, nhưng phải thấy được.
            log.warn("Không ghi được audit_log cho AllocationRequest {} ({}): {}",
                    ar.getId(), action, e.getMessage());
        }
    }

    /** Audit cho việc đổi ứng viên — khoá JSON là "candidate" thay vì "status". */
    private void auditCandidateChange(AllocationRequest ar, StaffMember from, StaffMember to) {
        try {
            auditService.log(currentUser.getAccount(), "AllocationRequest", ar.getId(),
                    "CHANGE_CANDIDATE",
                    from != null ? candidateJson(from.getFullName()) : null,
                    candidateJson(to.getFullName()));
        } catch (RuntimeException e) {
            log.warn("Không ghi được audit_log cho AllocationRequest {} (CHANGE_CANDIDATE): {}",
                    ar.getId(), e.getMessage());
        }
    }

    private String candidateJson(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return "{\"candidate\":\"" + fullName.trim().replace("\"", "'") + "\"}";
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
            case "PENDING"    -> "Chờ xử lý";
            case "SUBMITTED"  -> "Đã gửi";
            case "REVIEWED"   -> "Chờ PM duyệt";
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

    private AllocationRequestDto toDto(AllocationRequest a) {
        return AllocationRequestDto.builder()
                .id(a.getId())
                .projectId(a.getProject() != null ? a.getProject().getProjectId() : null)
                .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                .taskId(a.getTask() != null ? a.getTask().getTaskId() : null)
                .taskTitle(a.getTask() != null ? a.getTask().getTitle() : null)
                // Timeline để TL/PM đối chiếu ngay trên màn hình yêu cầu.
                .projectStartDate(a.getProject() != null ? a.getProject().getStartDate() : null)
                .projectEndDate(a.getProject() != null ? a.getProject().getEndDate() : null)
                .taskStartDate(a.getTask() != null ? a.getTask().getStartDate() : null)
                .taskDueDate(a.getTask() != null ? a.getTask().getDueDate() : null)
                .assignedTlStaffId(a.getReviewedByTl() != null ? a.getReviewedByTl().getStaffId() : null)
                .requestedByName(a.getRequestedByPm() != null ? a.getRequestedByPm().getFullName() : null)
                .requestedStaffId(a.getRequestedStaff() != null ? a.getRequestedStaff().getStaffId() : null)
                .requestedStaffName(a.getRequestedStaff() != null ? a.getRequestedStaff().getFullName() : null)
                .reviewedByTlName(a.getReviewedByTl() != null ? a.getReviewedByTl().getFullName() : null)
                .jobPositionId(a.getJobPosition() != null ? a.getJobPosition().getJobPositionId() : null)
                .jobPositionName(a.getJobPosition() != null ? a.getJobPosition().getName() : null)
                .jobLevelId(a.getJobLevel() != null ? a.getJobLevel().getJobLevelId() : null)
                .jobLevelName(a.getJobLevel() != null ? a.getJobLevel().getName() : null)
                .requiredSkillIds(a.getRequiredSkills() != null
                        ? a.getRequiredSkills().stream().map(Skillset::getSkillsetId).collect(Collectors.toList())
                        : List.of())
                .requiredSkillNames(a.getRequiredSkills() != null
                        ? a.getRequiredSkills().stream().map(Skillset::getName).collect(Collectors.toList())
                        : List.of())
                .quantity(a.getQuantity())
                .effortPercent(a.getEffortPercent())
                .startDate(a.getStartDate())
                .endDate(a.getEndDate())
                .status(a.getStatus())
                .requestNote(a.getRequestNote())
                .reviewNote(a.getReviewNote())
                .conflictId(a.getConflictId())
                .createdAt(a.getCreatedAt())
                .build();
    }
}
