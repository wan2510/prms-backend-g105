package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.task.MyTaskDto;
import com.g105.prms_backend.model.dto.task.ReviewTaskRequest;
import com.g105.prms_backend.model.entity.Staff;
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
    // Nguồn duy nhất của mọi con số effort. Service này KHÔNG tự tính phần trăm.
    private final EffortCalculationService effortCalc;

    /** Trạng thái Staff được phép bấm "xác nhận hoàn thành" từ đó. */
    private static final Set<String> CONFIRMABLE = Set.of("PENDING", "RECEIVED", "REQUESTING");

    // ── Staff ───────────────────────────────────────────────────────────

    /**
     * Danh sách task của chính người đăng nhập, kèm phần trăm công suất mà mỗi
     * task chiếm và đỉnh tải chung của người đó. Đỉnh tải được tính ĐÚNG MỘT LẦN
     * cho cả danh sách rồi gắn lên từng dòng, tránh gọi lặp theo số dòng.
     */
    public List<MyTaskDto> listMyTasks() {
        Integer me = currentUser.getStaff().getStaffId();
        return listOf(me);
    }

    // ── Reviewer khác (RM duyệt nghỉ phép cần xem task của NV xin nghỉ) ──
    /** Task đang được giao cho một staff bất kỳ (dùng khi RM duyệt đơn nghỉ phép). */
    public List<MyTaskDto> listByStaff(Integer staffId) {
        return listOf(staffId);
    }

    private List<MyTaskDto> listOf(Integer staffId) {
        BigDecimal peak = effortCalc.forDisplay(effortCalc.peakUtilizationFromToday(staffId));
        return taskRepo.findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(staffId)
                .stream().map(t -> toDto(t, peak)).collect(Collectors.toList());
    }

    /**
     * Staff NHẬN task PM vừa giao: PENDING (Chờ nhận) -> RECEIVED (Đã nhận).
     * Chỉ nhận được task giao cho chính mình và đang ở trạng thái PENDING.
     */
    @Transactional
    public MyTaskDto acceptTask(Long taskId) {
        Staff me = currentUser.getStaff();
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
        return toDtoWithPeak(taskRepo.save(t));
    }

    /**
     * Staff NỘP task đã làm xong -> SUBMITTED (chờ PM duyệt).
     * Đây cũng là cơ chế NỘP LẠI sau khi bị PM từ chối: task lúc đó ở REQUESTING,
     * vẫn nằm trong CONFIRMABLE nên Staff sửa xong bấm nộp lại là được.
     */
    @Transactional
    public MyTaskDto confirmDone(Long taskId) {
        Staff me = currentUser.getStaff();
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
        return toDtoWithPeak(taskRepo.save(t));
    }

    // ── Project Manager (người duyệt task nộp về) ───────────────────────

    /**
     * Task thuộc các dự án PM đang sở hữu, lọc theo trạng thái nếu có.
     *
     * <p>Danh sách này trải trên nhiều nhân sự nên đỉnh tải được lấy theo LÔ một
     * lần cho tất cả người liên quan; gọi từng dòng sẽ thành N+1 truy vấn.
     */
    public List<MyTaskDto> listForReview(String status) {
        Integer me = currentUser.getStaff().getStaffId();
        List<Task> tasks = taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)
                .stream()
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .collect(Collectors.toList());
        Map<Integer, BigDecimal> peaks = effortCalc.peakUtilizationOf(
                tasks.stream()
                        .map(Task::getAssignedStaff)
                        .filter(java.util.Objects::nonNull)
                        .map(Staff::getStaffId)
                        .collect(Collectors.toSet()));
        return tasks.stream().map(t -> toDto(t, peakFrom(peaks, t))).collect(Collectors.toList());
    }

    private BigDecimal peakFrom(Map<Integer, BigDecimal> peaks, Task t) {
        if (t.getAssignedStaff() == null) {
            return null;
        }
        BigDecimal raw = peaks.get(t.getAssignedStaff().getStaffId());
        return raw == null ? null : effortCalc.forDisplay(raw);
    }

    /**
     * PM duyệt / từ chối task Staff đã nộp.
     * APPROVE -> FULFILLED (hoàn thành). REJECT -> REQUESTING + lý do bắt buộc,
     * Staff thấy lý do ở màn Timesheet của tôi và nộp lại qua confirmDone.
     */
    @Transactional
    public MyTaskDto review(Long taskId, ReviewTaskRequest req) {
        Staff pm = currentUser.getStaff();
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
        return toDtoWithPeak(taskRepo.save(t));
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private Task getActive(Long id) {
        return taskRepo.findById(id).filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy task", HttpStatus.NOT_FOUND));
    }

    private String up(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }

    /**
     * Dựng DTO cho MỘT task đơn lẻ (kết quả của nhận / nộp / duyệt): đỉnh tải phải
     * đọc lại sau khi lưu vì trạng thái vừa đổi có thể đưa task ra khỏi hoặc trở
     * lại nhóm task hiệu lực, làm đỉnh tải thay đổi ngay lập tức.
     */
    private MyTaskDto toDtoWithPeak(Task t) {
        BigDecimal peak = t.getAssignedStaff() == null ? null
                : effortCalc.forDisplay(
                        effortCalc.peakUtilizationFromToday(t.getAssignedStaff().getStaffId()));
        return toDto(t, peak);
    }

    /**
     * @param staffPeak đỉnh tải của người được giao, đã tính sẵn ở cấp danh sách
     *                  để không phải truy vấn lại cho từng dòng
     */
    private MyTaskDto toDto(Task t, BigDecimal staffPeak) {
        // Chỉ task còn trong vòng đời hiệu lực và có đủ giờ kế hoạch + ngày mới
        // thực sự chiếm công suất; phần còn lại vẫn hiện số nhưng ghi rõ là không
        // được cộng vào tải, để nhân viên không hiểu nhầm mình đang bận vì task cũ.
        boolean counted = EffortCalculationService.ACTIVE_TASK_STATUSES.contains(up(t.getStatus()))
                && t.getPlannedHours() != null && t.getStartDate() != null && t.getDueDate() != null;
        return MyTaskDto.builder()
                .plannedHours(t.getPlannedHours())
                .effortPercent(effortCalc.forDisplay(effortCalc.effortPercentOf(
                        t.getPlannedHours(), t.getStartDate(), t.getDueDate())))
                .countedInWorkload(counted)
                .staffPeakUtilizationPercent(staffPeak)
                .projectManagerName(t.getProject() != null && t.getProject().getOwnerPm() != null
                        ? t.getProject().getOwnerPm().getFullName() : null)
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
