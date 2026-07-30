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
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.TaskWorkflowRepository;

import lombok.RequiredArgsConstructor;

/**
 * Workflow xác nhận hoàn thành Task qua màn Timesheet (task-based, dùng chung
 * entity Task + chk_task_status):
 *   PM giao task            -> PENDING
 *   Staff nhận task         -> RECEIVED
 *   Staff NỘP task đã xong  -> SUBMITTED   (chờ PM duyệt)
 *   PM duyệt                -> FULFILLED   (mark as done)
 *   PM từ chối              -> REQUESTING  (+ lý do; Staff sửa rồi NỘP LẠI)
 *
 * Người duyệt là PM chứ không phải TL: PM là người ra đề bài nên hiểu task rõ nhất,
 * còn TL chỉ đề xuất nhân sự lên cho PM duyệt (luồng Allocation).
 * Bảo mật enforced ở service: Staff chỉ thao tác task của mình; PM chỉ duyệt task
 * thuộc dự án mình sở hữu.
 *
 * UC-30 step 5 + GBR-08: mỗi lần trạng thái đổi, đẩy sang Azure DevOps qua
 * TaskService.syncStatusToAzure — lỗi sync chỉ ghi FAILED, không chặn nghiệp vụ.
 */
@Service
@RequiredArgsConstructor
public class TaskWorkflowService {

    private final TaskWorkflowRepository taskRepo;
    private final CurrentUserService currentUser;
    private final TaskService taskService; // UC-30: đẩy trạng thái sang Azure DevOps
    private final AssignmentRepository assignmentRepo; // trả % allocation khi task xong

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
        taskService.syncStatusToAzure(t); // UC-30 step 5
        return toDto(taskRepo.save(t));
    }

    /**
     * Staff NỘP task đã làm xong -> SUBMITTED (chờ PM duyệt).
     * Đây cũng là cơ chế NỘP LẠI sau khi bị PM từ chối: task lúc đó ở REQUESTING,
     * vẫn nằm trong CONFIRMABLE nên Staff sửa xong bấm nộp lại là được.
     */
    @Transactional
    public MyTaskDto confirmDone(Long taskId) {
        StaffMember me = currentUser.getStaff();
        Task t = getActive(taskId);
        if (t.getAssignedStaff() == null || !me.getStaffId().equals(t.getAssignedStaff().getStaffId())) {
            throw new AppException("Task này không được giao cho bạn", HttpStatus.FORBIDDEN);
        }
        if (!CONFIRMABLE.contains(up(t.getStatus()))) {
            throw new AppException("Không thể nộp: task đang ở trạng thái " + t.getStatus(),
                    HttpStatus.CONFLICT);
        }
        t.setStatus("SUBMITTED");
        t.setReviewNote(null);
        taskService.syncStatusToAzure(t); // UC-30 step 5
        return toDto(taskRepo.save(t));
    }

    // ── Project Manager (người duyệt task nộp về) ───────────────────────

    /** Task thuộc các dự án PM đang sở hữu, lọc theo trạng thái nếu có. */
    public List<MyTaskDto> listForReview(String status) {
        Integer me = currentUser.getStaff().getStaffId();
        return taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)
                .stream()
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .map(this::toDto).collect(Collectors.toList());
    }

    /**
     * PM duyệt / từ chối task Staff đã nộp.
     * APPROVE -> FULFILLED (hoàn thành). REJECT -> REQUESTING + lý do bắt buộc,
     * Staff thấy lý do ở màn Timesheet của tôi và nộp lại qua confirmDone.
     */
    @Transactional
    public MyTaskDto review(Long taskId, ReviewTaskRequest req) {
        StaffMember pm = currentUser.getStaff();
        Task t = getActive(taskId);
        var project = t.getProject();
        if (project == null || project.getOwnerPm() == null
                || !pm.getStaffId().equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM của dự án chứa task này", HttpStatus.FORBIDDEN);
        }
        if (!"SUBMITTED".equalsIgnoreCase(t.getStatus())) {
            throw new AppException("Task chưa được Staff nộp (hoặc đã xử lý)", HttpStatus.CONFLICT);
        }
        String action = req.getDecision() == null ? "" : req.getDecision().trim().toUpperCase();
        if ("APPROVE".equals(action)) {
            t.setStatus("FULFILLED"); // mark as done
            t.setReviewNote(null);
            // Task đã hoàn thành -> TRẢ LẠI công suất cho Staff: các allocation gắn
            // với task này chuyển CONFIRMED/ACTIVE -> COMPLETED nên không còn được
            // cộng vào tổng % phân bổ hiện tại của Staff (SCR-23 / SCR-24).
            // Allocation cấp dự án (task_id = NULL) KHÔNG bị ảnh hưởng.
            assignmentRepo.releaseAllocationsByTask(t.getTaskId());
        } else if ("REJECT".equals(action)) {
            if (req.getReason() == null || req.getReason().isBlank()) {
                throw new AppException("Cần nhập lý do khi từ chối", HttpStatus.BAD_REQUEST);
            }
            t.setStatus("REQUESTING"); // Staff sửa rồi nộp lại
            t.setReviewNote(req.getReason());
        } else {
            throw new AppException("decision không hợp lệ (APPROVE/REJECT)", HttpStatus.BAD_REQUEST);
        }
        taskService.syncStatusToAzure(t); // UC-30 step 5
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
