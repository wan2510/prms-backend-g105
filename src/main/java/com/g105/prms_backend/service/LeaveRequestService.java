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
import com.g105.prms_backend.model.entity.StaffMember;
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
        StaffMember me = currentUser.getStaff();
        return applyFilters(leaveRepo.findByStaff(me.getStaffId()), status, from, to);
    }

    /**  RM: all staff. */
    public List<LeaveRequestDto> listAll(String status, LocalDate from, LocalDate to) {
        return applyFilters(leaveRepo.findAllActive(), status, from, to);
    }

    /**  Staff creates a leave request (status PENDING). */
    @Transactional
    public LeaveRequestDto create(CreateLeaveRequestRequest req) {
        StaffMember me = currentUser.getStaff();

        // end date on or after start date
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("End date must be on or after the start date.",
                    HttpStatus.BAD_REQUEST);
        }
        // start date not in the past
        if (req.getStartDate().isBefore(LocalDate.now())) {
            throw new AppException("Ngày bắt đầu không được ở trong quá khứ.",
                    HttpStatus.BAD_REQUEST);
        }
        // no overlap with own PENDING or APPROVED requests
        if (leaveRepo.existsOverlapping(me.getStaffId(), req.getStartDate(), req.getEndDate())) {
            throw new AppException("You already have a leave request covering part of this period.",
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

    /**  Staff cancels an own request that is still PENDING. */
    @Transactional
    public LeaveRequestDto cancel(Long id) {
        StaffMember me = currentUser.getStaff();
        LeaveRequest l = leaveRepo.findById(id)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu nghỉ phép",
                        HttpStatus.NOT_FOUND));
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

    /** RM approves/rejects a PENDING request. */
    @Transactional
    public LeaveDecisionResponse decide(Long id, LeaveDecisionRequest req) {
        LeaveRequest l = leaveRepo.findById(id)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy yêu cầu nghỉ phép",
                        HttpStatus.NOT_FOUND));

        //  AF-01: only PENDING may be decided
        if (!HrStatus.is(l.getStatus(), HrStatus.LEAVE_PENDING)) {
            throw new AppException("This request has already been decided.", HttpStatus.CONFLICT);
        }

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
}