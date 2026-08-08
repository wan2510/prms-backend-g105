package com.g105.prms_backend.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.leave.CreateLeaveRequestRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionResponse;
import com.g105.prms_backend.model.dto.leave.LeaveRequestDto;
import com.g105.prms_backend.model.entity.LeaveRequest;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.LeaveRequestRepository;
import com.g105.prms_backend.util.HrStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LeaveRequestService {

    private final LeaveRequestRepository leaveRepo;
    private final AssignmentRepository assignmentRepo;
    private final CurrentUserService currentUser;
    private final AuditService audit;
    private final ConflictService conflictService;
    private final NotificationService notifications;       // FT-22

    private LeaveRequestDto toDto(LeaveRequest l) {
        return LeaveRequestDto.builder()
                .id(l.getLeaveRequestId())
                .staffId(l.getStaff().getStaffId())
                .staffName(l.getStaff().getFullName())
                .teamName(l.getStaff().getTeam() != null ? l.getStaff().getTeam().getTeamName() : null)
                .type(l.getType())
                .startDate(l.getStartDate())
                .endDate(l.getEndDate())
                .reason(l.getReason())
                .status(l.getStatus())
                .decisionReason(l.getDecisionReason())
                .decidedByName(l.getDecidedBy() != null ? l.getDecidedBy().getFullName() : null)
                .decidedAt(l.getDecidedAt())
                .createdAt(l.getCreatedAt())
                .build();
    }

    private List<LeaveRequestDto> applyFilters(List<LeaveRequest> list, String status,
                                               LocalDate from, LocalDate to) {
        return list.stream()
                .filter(l -> status == null || status.isBlank()
                        || l.getStatus().equalsIgnoreCase(status))
                .filter(l -> from == null || !l.getEndDate().isBefore(from))
                .filter(l -> to == null || !l.getStartDate().isAfter(to))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**  Staff: own requests only. */
    public List<LeaveRequestDto> listMine(String status, LocalDate from, LocalDate to) {
        Staff me = currentUser.getStaff();
        return applyFilters(leaveRepo.findByStaff(me.getStaffId()), status, from, to);
    }

    /**  RM/Director: toàn trung tâm — chỉ để XEM, không còn quyền duyệt. */
    public List<LeaveRequestDto> listAll(String status, LocalDate from, LocalDate to) {
        return applyFilters(leaveRepo.findAllActive(), status, from, to);
    }

    /**  TL: đơn của nhân viên trong team mình phụ trách — TL là người duyệt. */
    public List<LeaveRequestDto> listForTeamLead(String status, LocalDate from, LocalDate to) {
        Staff tl = currentUser.getStaff();
        return applyFilters(leaveRepo.findByTeamLead(tl.getStaffId()), status, from, to);
    }

    /**  Staff creates a leave request (status PENDING). */
    @Transactional
    public LeaveRequestDto create(CreateLeaveRequestRequest req) {
        Staff me = currentUser.getStaff();

        // end date on or after start date
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải bằng hoặc sau ngày bắt đầu.",
                    HttpStatus.BAD_REQUEST);
        }
        // start date not in the past
        if (req.getStartDate().isBefore(LocalDate.now())) {
            throw new AppException("Ngày bắt đầu không được ở trong quá khứ.",
                    HttpStatus.BAD_REQUEST);
        }
        // no overlap with own PENDING or APPROVED requests
        if (leaveRepo.existsOverlapping(me.getStaffId(), req.getStartDate(), req.getEndDate())) {
            throw new AppException("Bạn đã có đơn nghỉ phép trùng một phần khoảng thời gian này.",
                    HttpStatus.CONFLICT);
        }

        LeaveRequest saved = leaveRepo.save(LeaveRequest.builder()
                .staff(me)
                .type(req.getType())
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .reason(req.getReason())
                .status(HrStatus.LEAVE_PENDING)
                .build());

        audit.log(currentUser.getAccount(), "LeaveRequest", saved.getLeaveRequestId(),
                "CREATE", null, "{\"status\":\"PENDING\"}");
        return toDto(saved);
    }

    /**
     * Staff sửa lại đơn của mình khi còn PENDING — trước đây phải huỷ rồi tạo lại,
     * mà tạo lại thì lại vướng chốt trùng lịch với chính đơn cũ.
     */
    @Transactional
    public LeaveRequestDto update(Long id, CreateLeaveRequestRequest req) {
        Staff me = currentUser.getStaff();
        LeaveRequest l = getActive(id);

        if (!Objects.equals(l.getStaff().getStaffId(), me.getStaffId())) {
            throw new AppException("Bạn chỉ có thể sửa đơn của chính mình", HttpStatus.FORBIDDEN);
        }
        if (!HrStatus.is(l.getStatus(), HrStatus.LEAVE_PENDING)) {
            throw new AppException("Chỉ sửa được đơn đang chờ duyệt", HttpStatus.CONFLICT);
        }
        // Cùng bộ rule với create() để đơn sửa không lọt qua khe hở nào.
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải bằng hoặc sau ngày bắt đầu.",
                    HttpStatus.BAD_REQUEST);
        }
        if (req.getStartDate().isBefore(LocalDate.now())) {
            throw new AppException("Ngày bắt đầu không được ở trong quá khứ.",
                    HttpStatus.BAD_REQUEST);
        }
        // Loại chính đơn đang sửa khỏi phép kiểm tra trùng, nếu không sẽ tự chặn mình.
        if (leaveRepo.existsOverlappingExcluding(me.getStaffId(), id,
                req.getStartDate(), req.getEndDate())) {
            throw new AppException("Bạn đã có đơn nghỉ phép trùng một phần khoảng thời gian này.",
                    HttpStatus.CONFLICT);
        }

        l.setType(req.getType());
        l.setStartDate(req.getStartDate());
        l.setEndDate(req.getEndDate());
        l.setReason(req.getReason());
        l.setUpdatedAt(OffsetDateTime.now());
        leaveRepo.save(l);

        audit.log(currentUser.getAccount(), "LeaveRequest", id, "UPDATE", null,
                "{\"startDate\":\"" + req.getStartDate() + "\",\"endDate\":\""
                        + req.getEndDate() + "\"}");
        return toDto(l);
    }

    /**  Staff cancels an own request that is still PENDING. */
    @Transactional
    public LeaveRequestDto cancel(Long id) {
        Staff me = currentUser.getStaff();
        LeaveRequest l = getActive(id);
        if (!Objects.equals(l.getStaff().getStaffId(), me.getStaffId())) {
            throw new AppException("Bạn chỉ có thể huỷ yêu cầu của chính mình",
                    HttpStatus.FORBIDDEN);
        }
        if (!HrStatus.is(l.getStatus(), HrStatus.LEAVE_PENDING)) {
            throw new AppException("Chỉ huỷ được yêu cầu đang chờ duyệt", HttpStatus.CONFLICT);
        }
        String old = l.getStatus();
        l.setStatus(HrStatus.LEAVE_CANCELLED);
        l.setUpdatedAt(OffsetDateTime.now());
        leaveRepo.save(l);
        audit.log(currentUser.getAccount(), "LeaveRequest", id, "CANCEL",
                "{\"status\":\"" + old + "\"}", "{\"status\":\"CANCELLED\"}");
        return toDto(l);
    }

    /**
     * TL duyệt/từ chối đơn PENDING của nhân viên trong team mình (đổi từ RM sang TL
     * theo yêu cầu nghiệp vụ 2026-07 — TL là người duy nhất có `team_id` trong data
     * model nên mới thực sự phạm vi hoá được theo team).
     */
    @Transactional
    public LeaveDecisionResponse decide(Long id, LeaveDecisionRequest req) {
        LeaveRequest l = getActive(id);

        //  AF-01: only PENDING may be decided
        if (!HrStatus.is(l.getStatus(), HrStatus.LEAVE_PENDING)) {
            throw new AppException("Yêu cầu này đã được quyết định trước đó.", HttpStatus.CONFLICT);
        }
        requireLeadsTeamOf(l);

        boolean approve = "APPROVE".equalsIgnoreCase(req.getDecision());
        // rejection requires a reason
        if (!approve && (req.getReason() == null || req.getReason().isBlank())) {
            throw new AppException("Lý do từ chối là bắt buộc", HttpStatus.BAD_REQUEST);
        }

        String old = l.getStatus();
        l.setStatus(approve ? HrStatus.LEAVE_APPROVED : HrStatus.LEAVE_REJECTED);
        l.setDecisionReason(req.getReason());
        l.setDecidedBy(currentUser.getStaff());
        l.setDecidedAt(OffsetDateTime.now());
        l.setUpdatedAt(OffsetDateTime.now());
        leaveRepo.save(l);
        audit.log(currentUser.getAccount(), "LeaveRequest", id, "DECISION",
                "{\"status\":\"" + old + "\"}", "{\"status\":\"" + l.getStatus() + "\"}");

        // FT-22 — báo người nộp đơn; trước đây họ phải tự vào xem mới biết kết quả.
        notifications.notifyStaff(l.getStaff().getStaffId(), NotificationService.EVT_LEAVE_DECIDED,
                approve ? "Đơn nghỉ phép đã được duyệt" : "Đơn nghỉ phép bị từ chối",
                "Đơn nghỉ " + l.getStartDate() + " → " + l.getEndDate() + ": "
                        + (approve ? "ĐÃ DUYỆT" : "TỪ CHỐI")
                        + (l.getDecisionReason() != null ? ". Lý do: " + l.getDecisionReason() : "."));

        // approval succeeds, but warn about overlapping confirmed assignments
        String warning = null;
        List<LeaveDecisionResponse.AffectedAssignment> affected = List.of();
        if (approve) {
            affected = assignmentRepo.findActiveByStaff(l.getStaff().getStaffId()).stream()
                    .filter(a -> a.getStartDate() != null
                            && !a.getStartDate().isAfter(l.getEndDate())
                            && (a.getEndDate() == null || !a.getEndDate().isBefore(l.getStartDate())))
                    .map(a -> LeaveDecisionResponse.AffectedAssignment.builder()
                            .assignmentId(a.getAssignmentId())
                            .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                            .startDate(a.getStartDate())
                            .endDate(a.getEndDate())
                            .allocationPercent(a.getAllocationPercent() != null
                                    ? a.getAllocationPercent().intValue() : null)
                            .build())
                    .collect(Collectors.toList());
            if (!affected.isEmpty()) {
                warning = "Nhân viên có phân công đang hoạt động trùng với thời gian nghỉ phép. "
                        + "Vui lòng rà soát các phân công bị ảnh hưởng.";
                // Tự tạo conflict LEAVE_CONFLICT để RM/Director theo dõi & xử lý.
                conflictService.createLeaveConflict(l.getStaff().getStaffId(),
                        "Nhân viên " + l.getStaff().getFullName() + " được duyệt nghỉ phép "
                        + l.getStartDate() + " → " + l.getEndDate() + " trùng " + affected.size()
                        + " phân công đang hiệu lực.");
            }
        }

        return LeaveDecisionResponse.builder()
                .request(toDto(l))
                .warning(warning)
                .affectedAssignments(affected)
                .build();
    }

    /**
     * RM yêu cầu TL xem xét lại một đơn đã quyết định: đưa đơn về PENDING và xoá
     * dấu quyết định cũ, kèm lý do để TL biết vì sao bị mở lại. RM không tự quyết
     * được nữa — đây là cách RM còn tác động vào luồng.
     */
    @Transactional
    public LeaveRequestDto reopen(Long id, LeaveDecisionRequest req) {
        LeaveRequest l = getActive(id);

        boolean decided = HrStatus.is(l.getStatus(), HrStatus.LEAVE_APPROVED)
                || HrStatus.is(l.getStatus(), HrStatus.LEAVE_REJECTED);
        if (!decided) {
            throw new AppException(
                    "Chỉ yêu cầu xem xét lại được đơn đã duyệt hoặc đã từ chối",
                    HttpStatus.CONFLICT);
        }
        if (req == null || req.getReason() == null || req.getReason().isBlank()) {
            throw new AppException("Lý do yêu cầu xem xét lại là bắt buộc",
                    HttpStatus.BAD_REQUEST);
        }

        String old = l.getStatus();
        l.setStatus(HrStatus.LEAVE_PENDING);
        // reject_reason chỉ dài 300 ký tự và endpoint này không chạy @Valid,
        // nên phải tự cắt để không rơi xuống lỗi DB.
        String prefix = "[RM yêu cầu xem xét lại] ";
        String body = req.getReason().trim();
        int room = 300 - prefix.length();
        l.setDecisionReason(prefix + (body.length() > room ? body.substring(0, room) : body));
        l.setDecidedBy(null);
        l.setDecidedAt(null);
        l.setUpdatedAt(OffsetDateTime.now());
        leaveRepo.save(l);

        audit.log(currentUser.getAccount(), "LeaveRequest", id, "REOPEN",
                "{\"status\":\"" + old + "\"}", "{\"status\":\"PENDING\"}");

        // FT-22 — đơn quay lại PENDING: báo cả người nộp lẫn TL phải duyệt lại.
        Staff owner = l.getStaff();
        String title = "Đơn nghỉ phép được yêu cầu xem xét lại";
        String msg = "Đơn nghỉ " + l.getStartDate() + " → " + l.getEndDate()
                + " của " + owner.getFullName() + " quay lại trạng thái chờ duyệt. "
                + l.getDecisionReason();
        notifications.notifyStaff(owner.getStaffId(),
                NotificationService.EVT_LEAVE_REOPENED, title, msg);
        if (owner.getTeam() != null && owner.getTeam().getTeamLead() != null) {
            notifications.notifyStaff(owner.getTeam().getTeamLead().getStaffId(),
                    NotificationService.EVT_LEAVE_REOPENED, title, msg);
        }
        return toDto(l);
    }

    /** TL chỉ được quyết đơn của nhân viên thuộc team mình phụ trách. */
    private void requireLeadsTeamOf(LeaveRequest l) {
        Staff tl = currentUser.getStaff();
        Staff staff = l.getStaff();
        boolean leads = staff.getTeam() != null
                && staff.getTeam().getTeamLead() != null
                && Objects.equals(staff.getTeam().getTeamLead().getStaffId(), tl.getStaffId());
        if (!leads) {
            throw new AppException(
                    staff.getFullName() + " không thuộc team bạn phụ trách nên bạn không duyệt được đơn này.",
                    HttpStatus.FORBIDDEN);
        }
    }

    private LeaveRequest getActive(Long id) {
        return leaveRepo.findById(id)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu nghỉ phép",
                        HttpStatus.NOT_FOUND));
    }
}