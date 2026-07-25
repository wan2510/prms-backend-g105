package com.g105.prms_backend.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.task.MyTaskDto;
import com.g105.prms_backend.model.dto.task.ReviewTaskRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.TaskWorkflowRepository;

import lombok.RequiredArgsConstructor;

/**
 * Workflow xác nhận hoàn thành Task qua màn Timesheet (task-based, dùng chung
 * entity Task + chk_task_status):
 *   PM giao task -> PENDING
 *   Staff xác nhận đã xong  -> SUBMITTED   (chờ TL duyệt)
 *   TL duyệt                -> FULFILLED   (mark as done)
 *   TL từ chối              -> REQUESTING  (+ lý do; Staff phải gửi lại)
 * Bảo mật enforced ở service: Staff chỉ thao tác task của mình; TL chỉ duyệt
 * task của nhân sự trong team mình phụ trách.
 */
@Service
@RequiredArgsConstructor
public class TaskWorkflowService {

    private final TaskWorkflowRepository taskRepo;
    private final CurrentUserService currentUser;

    /** Trạng thái Staff được phép bấm "xác nhận hoàn thành" từ đó. */
    private static final Set<String> CONFIRMABLE = Set.of("PENDING", "RECEIVED", "REQUESTING");

    // ── Staff ───────────────────────────────────────────────────────────

    public List<MyTaskDto> listMyTasks() {
        Integer me = currentUser.getStaff().getStaffId();
        return taskRepo.findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    // ── Reviewer khác (RM duyệt nghỉ phép cần xem task của NV xin nghỉ) ──
    /** Task đang được giao cho một staff bất kỳ (dùng khi RM duyệt đơn nghỉ phép). */
    public List<MyTaskDto> listByStaff(Integer staffId) {
        return taskRepo.findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(staffId)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    /**
     * Staff NHẬN task PM vừa giao: PENDING (Chờ nhận) -> RECEIVED (Đã nhận).
     * Chỉ nhận được task giao cho chính mình và đang ở trạng thái PENDING.
     */
    @Transactional
    public MyTaskDto acceptTask(Long taskId) {
        StaffMember me = currentUser.getStaff();
        Task t = getActive(taskId);
        if (t.getAssignedStaff() == null || !me.getStaffId().equals(t.getAssignedStaff().getStaffId())) {
            throw new AppException("Task này không được giao cho bạn", HttpStatus.FORBIDDEN);
        }
        if (!"PENDING".equals(up(t.getStatus()))) {
            throw new AppException("Chỉ nhận được task đang ở trạng thái Chờ nhận (PENDING)",
                    HttpStatus.CONFLICT);
        }
        t.setStatus("RECEIVED");
        return toDto(taskRepo.save(t));
    }

    @Transactional
    public MyTaskDto confirmDone(Long taskId) {
        StaffMember me = currentUser.getStaff();
        Task t = getActive(taskId);
        if (t.getAssignedStaff() == null || !me.getStaffId().equals(t.getAssignedStaff().getStaffId())) {
            throw new AppException("Task này không được giao cho bạn", HttpStatus.FORBIDDEN);
        }
        if (!CONFIRMABLE.contains(up(t.getStatus()))) {
            throw new AppException("Không thể xác nhận: task đang ở trạng thái " + t.getStatus(),
                    HttpStatus.CONFLICT);
        }
        t.setStatus("SUBMITTED");
        t.setReviewNote(null);
        return toDto(taskRepo.save(t));
    }

    // ── Team Lead ───────────────────────────────────────────────────────

    public List<MyTaskDto> listTeamForReview(String status) {
        Integer me = currentUser.getStaff().getStaffId();
        return taskRepo.findByAssignedStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)
                .stream()
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public MyTaskDto review(Long taskId, ReviewTaskRequest req) {
        StaffMember tl = currentUser.getStaff();
        Task t = getActive(taskId);
        var team = t.getAssignedStaff() != null ? t.getAssignedStaff().getTeam() : null;
        if (team == null || team.getTeamLead() == null
                || !tl.getStaffId().equals(team.getTeamLead().getStaffId())) {
            throw new AppException("Bạn không phải Team Lead của nhân sự thực hiện task này", HttpStatus.FORBIDDEN);
        }
        if (!"SUBMITTED".equalsIgnoreCase(t.getStatus())) {
            throw new AppException("Task chưa được Staff gửi xác nhận (hoặc đã xử lý)", HttpStatus.CONFLICT);
        }
        String action = req.getDecision() == null ? "" : req.getDecision().trim().toUpperCase();
        if ("APPROVE".equals(action)) {
            t.setStatus("FULFILLED"); // mark as done
            t.setReviewNote(null);
        } else if ("REJECT".equals(action)) {
            if (req.getReason() == null || req.getReason().isBlank()) {
                throw new AppException("Cần nhập lý do khi từ chối", HttpStatus.BAD_REQUEST);
            }
            t.setStatus("REQUESTING"); // Staff phải gửi lại
            t.setReviewNote(req.getReason());
        } else {
            throw new AppException("decision không hợp lệ (APPROVE/REJECT)", HttpStatus.BAD_REQUEST);
        }
        return toDto(taskRepo.save(t));
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private Task getActive(Long id) {
        return taskRepo.findById(id).filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy task", HttpStatus.NOT_FOUND));
    }

    private String up(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }

    private MyTaskDto toDto(Task t) {
        return MyTaskDto.builder()
                .taskId(t.getTaskId())
                .title(t.getTitle())
                .description(t.getDescription())
                .status(t.getStatus())
                .projectId(t.getProject() != null ? t.getProject().getProjectId() : null)
                .projectName(t.getProject() != null ? t.getProject().getProjectName() : null)
                .milestoneId(t.getMilestone() != null ? t.getMilestone().getMilestoneId() : null)
                .milestoneName(t.getMilestone() != null ? t.getMilestone().getName() : null)
                .startDate(t.getStartDate())
                .dueDate(t.getDueDate())
                .priority(t.getPriority())
                .assignedStaffId(t.getAssignedStaff() != null ? t.getAssignedStaff().getStaffId() : null)
                .assignedStaffName(t.getAssignedStaff() != null ? t.getAssignedStaff().getFullName() : null)
                .reviewNote(t.getReviewNote())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
