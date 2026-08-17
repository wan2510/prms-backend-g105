package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.timesheet.CreateTimesheetRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDecisionRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDto;
import com.g105.prms_backend.model.dto.timesheet.TimesheetProjectOptionDto;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Timesheet;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.TimesheetRepository;

import lombok.RequiredArgsConstructor;

/**
 * BF-07 — Timesheet logging & approval.
 * Staff ghi giờ theo dự án đã được phân công; TL (theo team) hoặc PM (theo dự án)
 * duyệt/từ chối. Bản ghi APPROVED/REJECTED không sửa/xoá được (GBR-07).
 */
@Service
@RequiredArgsConstructor
public class TimesheetService {

    private final TimesheetRepository timesheetRepo;
    private final AssignmentRepository assignmentRepo;
    private final ProjectRepository projectRepo;
    private final CurrentUserService currentUser;

    // ── Staff ───────────────────────────────────────────────────────────

    public List<TimesheetDto> listMine(String status) {
        Integer me = currentUser.getStaff().getStaffId();
        return timesheetRepo.findByStaff_StaffIdAndDeletedFalseOrderByWorkDateDesc(me).stream()
                .filter(t -> matchStatus(t, status))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /** Dự án Staff được phép ghi giờ = các dự án họ có assignment. */
    public List<TimesheetProjectOptionDto> myProjectOptions() {
        Integer me = currentUser.getStaff().getStaffId();
        Map<Long, TimesheetProjectOptionDto> byId = new LinkedHashMap<>();
        for (var a : assignmentRepo.findAllByStaffOrderByStartDateDesc(me)) {
            Project p = a.getProject();
            if (p != null && !byId.containsKey(p.getProjectId())) {
                byId.put(p.getProjectId(), new TimesheetProjectOptionDto(p.getProjectId(), p.getProjectName()));
            }
        }
        return new ArrayList<>(byId.values());
    }

    @Transactional
    public TimesheetDto create(CreateTimesheetRequest req) {
        Staff staff = currentUser.getStaff();

        Project project = projectRepo.findById(req.getProjectId())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));

        // BF-07: chỉ ghi cho dự án mình CÓ phân công (nếu không → reject, exception path).
        var myAllocs = assignmentRepo.findAllByStaffOrderByStartDateDesc(staff.getStaffId()).stream()
                .filter(a -> a.getProject() != null
                        && req.getProjectId().equals(a.getProject().getProjectId()))
                .toList();
        if (myAllocs.isEmpty()) {
            throw new AppException("Bạn chưa được phân công vào dự án này nên không thể ghi timesheet.",
                    HttpStatus.FORBIDDEN);
        }

        // BF-07 exception path: ngày công phải NẰM TRONG khoảng thời gian của một phân
        // bổ vào dự án đó — không cho chấm công ngoài timeline (trước ngày bắt đầu hay
        // sau ngày kết thúc phân bổ).
        boolean withinTimeline = myAllocs.stream().anyMatch(a ->
                a.getStartDate() != null && a.getEndDate() != null
                        && !req.getWorkDate().isBefore(a.getStartDate())
                        && !req.getWorkDate().isAfter(a.getEndDate()));
        if (!withinTimeline) {
            throw new AppException(
                    "Ngày " + req.getWorkDate() + " nằm ngoài thời gian bạn được phân công vào dự án này. "
                            + "Chỉ chấm công trong khoảng thời gian của phân bổ.",
                    HttpStatus.BAD_REQUEST);
        }

        // GBR: 1 bản ghi / staff / project / ngày
        if (timesheetRepo.existsByStaff_StaffIdAndProject_ProjectIdAndWorkDateAndDeletedFalse(
                staff.getStaffId(), req.getProjectId(), req.getWorkDate())) {
            throw new AppException("Đã có timesheet cho dự án này trong ngày " + req.getWorkDate(),
                    HttpStatus.CONFLICT);
        }

        Timesheet ts = Timesheet.builder()
                .staff(staff)
                .project(project)
                .workDate(req.getWorkDate())
                .loggedHours(req.getLoggedHours())
                .note(req.getNote())
                .status("SUBMITTED")
                .deleted(false)
                .build();
        return toDto(timesheetRepo.save(ts));
    }

    @Transactional
    public void delete(Long id) {
        Integer me = currentUser.getStaff().getStaffId();
        Timesheet ts = timesheetRepo.findById(id)
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy timesheet", HttpStatus.NOT_FOUND));
        if (ts.getStaff() == null || !me.equals(ts.getStaff().getStaffId())) {
            throw new AppException("Chỉ được xoá timesheet của chính mình", HttpStatus.FORBIDDEN);
        }
        if (!"SUBMITTED".equals(ts.getStatus())) {
            throw new AppException("Chỉ xoá được timesheet đang chờ duyệt", HttpStatus.CONFLICT);
        }
        ts.setDeleted(true);
        timesheetRepo.save(ts);
    }

    /**
     * BF-07 (step 14): Staff SỬA & NỘP LẠI một timesheet đã bị TỪ CHỐI.
     * Cập nhật số giờ / ghi chú rồi đưa về SUBMITTED để TL/PM duyệt lại; xoá dấu
     * từ chối & người duyệt cũ. Chỉ chủ sở hữu và chỉ bản REJECTED mới sửa được.
     */
    @Transactional
    public TimesheetDto resubmit(Long id, CreateTimesheetRequest req) {
        Integer me = currentUser.getStaff().getStaffId();
        Timesheet ts = timesheetRepo.findById(id)
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy timesheet", HttpStatus.NOT_FOUND));
        if (ts.getStaff() == null || !me.equals(ts.getStaff().getStaffId())) {
            throw new AppException("Chỉ được sửa timesheet của chính mình", HttpStatus.FORBIDDEN);
        }
        if (!"REJECTED".equals(ts.getStatus())) {
            throw new AppException("Chỉ sửa & nộp lại được timesheet đã bị từ chối", HttpStatus.CONFLICT);
        }
        if (req.getLoggedHours() != null) ts.setLoggedHours(req.getLoggedHours());
        ts.setNote(req.getNote());
        ts.setStatus("SUBMITTED");
        ts.setRejectReason(null);
        ts.setReviewedBy(null);
        ts.setReviewedAt(null);
        return toDto(timesheetRepo.save(ts));
    }

    // ── Reviewer (TL / PM) ──────────────────────────────────────────────

    public List<TimesheetDto> listForReview(String scope, String status) {
        Integer me = currentUser.getStaff().getStaffId();
        List<Timesheet> base = "PM".equals(scope)
                ? timesheetRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByWorkDateDesc(me)
                : timesheetRepo.findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(me);
        return base.stream()
                .filter(t -> matchStatus(t, status))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public TimesheetDto decide(Long id, String scope, TimesheetDecisionRequest req) {
        Staff reviewer = currentUser.getStaff();
        Timesheet ts = timesheetRepo.findById(id)
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy timesheet", HttpStatus.NOT_FOUND));

        authorizeReviewer(ts, scope, reviewer.getStaffId());

        if (!"SUBMITTED".equals(ts.getStatus())) {
            throw new AppException("Timesheet này đã được xử lý", HttpStatus.CONFLICT);
        }

        String action = req.getDecision() == null ? "" : req.getDecision().trim().toUpperCase();
        if ("APPROVE".equals(action)) {
            ts.setStatus("APPROVED");
            ts.setRejectReason(null);
        } else if ("REJECT".equals(action)) {
            if (req.getRejectReason() == null || req.getRejectReason().isBlank()) {
                throw new AppException("Cần nhập lý do khi từ chối", HttpStatus.BAD_REQUEST);
            }
            ts.setStatus("REJECTED");
            ts.setRejectReason(req.getRejectReason());
        } else {
            throw new AppException("decision không hợp lệ (APPROVE/REJECT)", HttpStatus.BAD_REQUEST);
        }
        ts.setReviewedBy(reviewer);
        ts.setReviewedAt(OffsetDateTime.now());
        return toDto(timesheetRepo.save(ts));
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private void authorizeReviewer(Timesheet ts, String scope, Integer reviewerId) {
        if ("PM".equals(scope)) {
            Project p = ts.getProject();
            if (p == null || p.getOwnerPm() == null || !reviewerId.equals(p.getOwnerPm().getStaffId())) {
                throw new AppException("Bạn không phải PM của dự án chứa timesheet này", HttpStatus.FORBIDDEN);
            }
        } else { // TL
            var team = ts.getStaff() != null ? ts.getStaff().getTeam() : null;
            if (team == null || team.getTeamLead() == null
                    || !reviewerId.equals(team.getTeamLead().getStaffId())) {
                throw new AppException("Bạn không phải Team Lead của nhân sự này", HttpStatus.FORBIDDEN);
            }
        }
    }

    private boolean matchStatus(Timesheet t, String status) {
        return status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus());
    }

    private TimesheetDto toDto(Timesheet t) {
        return TimesheetDto.builder()
                .timesheetId(t.getTimesheetId())
                .staffId(t.getStaff() != null ? t.getStaff().getStaffId() : null)
                .staffName(t.getStaff() != null ? t.getStaff().getFullName() : null)
                .projectId(t.getProject() != null ? t.getProject().getProjectId() : null)
                .projectName(t.getProject() != null ? t.getProject().getProjectName() : null)
                .workDate(t.getWorkDate())
                .loggedHours(t.getLoggedHours())
                .note(t.getNote())
                .status(t.getStatus())
                .rejectReason(t.getRejectReason())
                .reviewedByName(t.getReviewedBy() != null ? t.getReviewedBy().getFullName() : null)
                .reviewedAt(t.getReviewedAt())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
