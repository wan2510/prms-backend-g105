package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.task.CreateTaskRequest;
import com.g105.prms_backend.model.dto.task.TaskDto;
import com.g105.prms_backend.model.dto.task.TaskAssignableStaffDto;
import com.g105.prms_backend.model.dto.task.UpdateTaskRequest;
import com.g105.prms_backend.model.entity.Milestone;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectScope;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

import lombok.RequiredArgsConstructor;

/**
 * BF-03 / FT-23 — Task management cho PM (hybrid: PRMS là nguồn chuẩn, sync tuỳ
 * chọn sang Azure DevOps work item). Sync thất bại KHÔNG chặn nghiệp vụ (GBR-08).
 */
@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepo;
    private final ProjectRepository projectRepo;
    private final MilestoneRepository milestoneRepo;
    private final ProjectScopeRepository scopeRepo;
    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    private final CurrentUserService currentUser;
    private final AzureDevOpsClient azure;

    // ── đọc ─────────────────────────────────────────────────────────────

    public List<TaskDto> list(Long projectId, Long milestoneId) {
        // SCR-28: Director xem read-only TOÀN BỘ task (lọc theo projectId/milestone nếu có).
        if (currentUser.hasRole("DIRECTOR")) {
            List<Task> all = (projectId != null)
                    ? taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(projectId)
                    : taskRepo.findByDeletedFalseOrderByCreatedAtDesc();
            return all.stream()
                    .filter(t -> matchesMilestone(t, milestoneId))
                    .map(this::toDto).collect(Collectors.toList());
        }
        Integer me = currentUser.getStaff().getStaffId();
        List<Task> tasks = (projectId != null)
                ? taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(projectId)
                : taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me);
        // Chỉ trả task thuộc dự án PM sở hữu; lọc thêm theo milestone nếu có.
        return tasks.stream()
                .filter(t -> t.getProject() != null && t.getProject().getOwnerPm() != null
                        && me.equals(t.getProject().getOwnerPm().getStaffId()))
                .filter(t -> matchesMilestone(t, milestoneId))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private boolean matchesMilestone(Task t, Long milestoneId) {
        if (milestoneId == null) return true;
        return t.getMilestone() != null && milestoneId.equals(t.getMilestone().getMilestoneId());
    }

    /** SCR-30: PM chỉ thấy staff có allocation CONFIRMED/ACTIVE sinh từ request đã duyệt. */
    public List<TaskAssignableStaffDto> listAssignableStaff(Long projectId) {
        requireOwnedProject(projectId);
        return assignmentRepo.findTaskAssignableByProject(projectId).stream()
                .collect(Collectors.toMap(
                        a -> a.getStaff().getStaffId(),
                        a -> TaskAssignableStaffDto.builder()
                                .staffId(a.getStaff().getStaffId())
                                .fullName(a.getStaff().getFullName())
                                .allocationPercent(a.getAllocationPercent())
                                .build(),
                        (left, right) -> left,
                        java.util.LinkedHashMap::new))
                .values().stream().toList();
    }

    // ── tạo ─────────────────────────────────────────────────────────────

    @Transactional
    public TaskDto create(CreateTaskRequest req) {
        Project project = requireOwnedProject(req.getProjectId());

        Task task = Task.builder()
                .project(project)
                .milestone(resolveMilestone(req.getMilestoneId(), project))
                .scope(resolveScope(req.getScopeId(), project))
                .assignedStaff(resolveStaff(req.getAssignedStaffId(), project))
                .title(req.getTitle())
                .description(req.getDescription())
                .status(normalizeStatus(req.getStatus()))
                .azureSyncStatus("NOT_SYNCED")
                .deleted(false)
                .build();
        task = taskRepo.save(task);

        if (req.isSyncToAzure()) {
            pushToAzureSafe(task, /* create */ true);
            task = taskRepo.save(task);
        }
        return toDto(task);
    }

    // ── cập nhật ────────────────────────────────────────────────────────

    @Transactional
    public TaskDto update(Long id, UpdateTaskRequest req) {
        Task task = requireOwnedTask(id);

        if (req.getTitle() != null) task.setTitle(req.getTitle());
        if (req.getDescription() != null) task.setDescription(req.getDescription());
        // FT-28: KHÔNG cho PM sửa status bằng tay — trạng thái task hoàn toàn tự động
        // theo luồng nhận / nộp / duyệt (TaskWorkflowService) và inbound sync Azure.
        // SCR-30: chỉ đổi assignee khi field CÓ MẶT trong request; null tường minh = unassign.
        if (req.isAssignedStaffIdPresent()) task.setAssignedStaff(resolveStaff(req.getAssignedStaffId(), task.getProject()));
        if (req.isMilestoneIdPresent()) task.setMilestone(resolveMilestone(req.getMilestoneId(), task.getProject()));
        if (req.isScopeIdPresent()) task.setScope(resolveScope(req.getScopeId(), task.getProject()));

        if (req.isSyncToAzure() && task.getAzureWorkItemId() != null) {
            pushToAzureSafe(task, /* create */ false);
        }
        return toDto(taskRepo.save(task));
    }

    /**
     * UC-30 step 5 — đẩy thay đổi trạng thái do LUỒNG NGHIỆP VỤ sinh ra (Staff nhận /
     * Staff nộp / PM duyệt - từ chối) sang Azure DevOps.
     *
     * Không kiểm tra "PM sở hữu" vì caller (TaskWorkflowService) đã tự kiểm tra quyền
     * của người thao tác. Chỉ CẬP NHẬT work item đã liên kết, không tạo mới, để luồng
     * của Staff không tự sinh work item ngoài ý muốn của PM.
     * GBR-08: mọi lỗi sync được nuốt bên trong pushToAzureSafe -> không chặn nghiệp vụ.
     */
    public void syncStatusToAzure(Task task) {
        if (task == null || task.getAzureWorkItemId() == null) return;
        pushToAzureSafe(task, /* create */ false);
    }

    @Transactional
    public void delete(Long id) {
        Task task = requireOwnedTask(id);
        task.setDeleted(true);
        taskRepo.save(task);
    }

    /** Đẩy task hiện có sang Azure (tạo work item nếu chưa có, ngược lại cập nhật). */
    @Transactional
    public TaskDto sync(Long id) {
        Task task = requireOwnedTask(id);
        pushToAzureSafe(task, task.getAzureWorkItemId() == null);
        return toDto(taskRepo.save(task));
    }

    /**
     * Inbound sync — kéo work item từ Azure DevOps về PRMS cho một dự án đã liên
     * kết (upsert theo azureWorkItemId): item chưa có -> tạo Task mới; đã có ->
     * cập nhật tiêu đề & trạng thái theo Azure.
     */
    @Transactional
    public List<TaskDto> importFromAzure(Long projectId) {
        Project project = requireOwnedProject(projectId);
        return importForProject(project);
    }

    /**
     * SCR-53 — phần import lõi, tách ra để Admin Manual Sync (SystemConfigService)
     * chạy được trên MỌI project đã liên kết mà không vướng check "PM sở hữu".
     * Luồng PM (importFromAzure) vẫn giữ nguyên owner check ở trên.
     */
    @Transactional
    public List<TaskDto> importForProject(Project project) {
        if (!azure.isConfigured()) {
            throw new AppException("Azure DevOps chưa được cấu hình.", HttpStatus.SERVICE_UNAVAILABLE);
        }
        String azureProjectId = project.getAzureDevopsProjectId();
        if (azureProjectId == null || azureProjectId.isBlank()) {
            throw new AppException("Dự án chưa liên kết Azure Project Id — hãy điền ở màn Projects của tôi.",
                    HttpStatus.BAD_REQUEST);
        }

        var existing = taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(project.getProjectId());
        java.util.Map<Long, Task> byWorkItem = existing.stream()
                .filter(t -> t.getAzureWorkItemId() != null)
                .collect(Collectors.toMap(Task::getAzureWorkItemId, t -> t, (a, b) -> a));

        List<TaskDto> result = new java.util.ArrayList<>();
        for (var wi : azure.listWorkItems(azureProjectId)) {
            Task task = byWorkItem.get(wi.getId());
            if (task == null) {
                task = Task.builder()
                        .project(project)
                        .title(wi.getTitle() != null ? wi.getTitle() : "(không tiêu đề)")
                        .status(prmsStatusFromAzure(wi.getState()))
                        .azureWorkItemId(wi.getId())
                        .azureSyncStatus("SYNCED")
                        .deleted(false)
                        .build();
            } else {
                if (wi.getTitle() != null) task.setTitle(wi.getTitle());
                task.setStatus(prmsStatusFromAzure(wi.getState()));
                task.setAzureSyncStatus("SYNCED");
                task.setUpdatedAt(OffsetDateTime.now());
            }
            Task saved = taskRepo.save(task);
            // Đồng bộ Azure là ĐƯỜNG THỨ HAI đưa task về FULFILLED (ngoài PM duyệt ở
            // TaskWorkflowService). Trả % allocation ở đây luôn để hai đường cho ra
            // cùng một kết quả. Query idempotent: chỉ đụng dòng CONFIRMED/ACTIVE.
            if ("FULFILLED".equalsIgnoreCase(saved.getStatus())) {
                assignmentRepo.releaseAllocationsByTask(saved.getTaskId());
            }
            result.add(toDto(saved));
        }
        return result;
    }

    private String prmsStatusFromAzure(String state) {
        if (state == null) return "PENDING";
        String s = state.trim().toLowerCase();
        if (s.equals("doing") || s.equals("active") || s.equals("in progress")) return "RECEIVED";
        if (s.equals("done") || s.equals("closed") || s.equals("completed") || s.equals("resolved")) return "FULFILLED";
        if (s.equals("removed")) return "CANCELLED";
        return "PENDING";
    }

    // ── Azure sync (an toàn) ────────────────────────────────────────────

    private void pushToAzureSafe(Task task, boolean create) {
        String azureProjectId = task.getProject().getAzureDevopsProjectId();
        if (!azure.isConfigured() || azureProjectId == null || azureProjectId.isBlank()) {
            task.setAzureSyncStatus("NOT_SYNCED");
            return;
        }
        try {
            if (create) {
                var wi = azure.createWorkItem(azureProjectId, "Task", task.getTitle(), task.getDescription());
                task.setAzureWorkItemId(wi.getId());
            } else {
                azure.updateWorkItem(task.getAzureWorkItemId(), task.getTitle(), azureState(task.getStatus()));
            }
            task.setAzureSyncStatus("SYNCED");
            task.setUpdatedAt(OffsetDateTime.now());
        } catch (Exception e) {
            // GBR-08: không chặn nghiệp vụ khi sync lỗi
            task.setAzureSyncStatus("FAILED");
        }
    }

    private String azureState(String prmsStatus) {
        if (prmsStatus == null) return "To Do";
        return switch (prmsStatus.toUpperCase()) {
            case "RECEIVED", "REQUESTING", "CHECKED", "SUBMITTED" -> "Doing";
            case "FULFILLED", "CANCELLED" -> "Done";
            default -> "To Do"; // PENDING
        };
    }

    // ── helpers ─────────────────────────────────────────────────────────

    /** Bộ giá trị DUY NHẤT khớp DB CHECK `chk_task_status`. */
    private static final java.util.Set<String> VALID_STATUS = java.util.Set.of(
            "PENDING", "RECEIVED", "REQUESTING", "CHECKED", "SUBMITTED", "FULFILLED", "CANCELLED");

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "PENDING";
        String s = status.trim().toUpperCase();
        if (VALID_STATUS.contains(s)) return s;
        throw new AppException(
                "Trạng thái task không hợp lệ (PENDING/RECEIVED/REQUESTING/CHECKED/SUBMITTED/FULFILLED/CANCELLED)",
                HttpStatus.BAD_REQUEST);
    }

    private Project requireOwnedProject(Long projectId) {
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));
        Integer me = currentUser.getStaff().getStaffId();
        if (project.getOwnerPm() == null || !me.equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM của dự án này", HttpStatus.FORBIDDEN);
        }
        return project;
    }

    private Task requireOwnedTask(Long id) {
        Task task = taskRepo.findById(id)
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy task", HttpStatus.NOT_FOUND));
        Integer me = currentUser.getStaff().getStaffId();
        if (task.getProject() == null || task.getProject().getOwnerPm() == null
                || !me.equals(task.getProject().getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM của dự án chứa task này", HttpStatus.FORBIDDEN);
        }
        return task;
    }

    private Milestone resolveMilestone(Long milestoneId, Project project) {
        if (milestoneId == null) return null;
        Milestone m = milestoneRepo.findById(milestoneId)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy milestone", HttpStatus.NOT_FOUND));
        if (m.getProject() == null || project == null
                || !project.getProjectId().equals(m.getProject().getProjectId())) {
            throw new AppException("Milestone không thuộc dự án của task này", HttpStatus.BAD_REQUEST);
        }
        return m;
    }

    private ProjectScope resolveScope(Long scopeId, Project project) {
        if (scopeId == null) return null;
        ProjectScope scope = scopeRepo.findById(scopeId)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy scope item", HttpStatus.NOT_FOUND));
        if (scope.getProject() == null || project == null
                || !project.getProjectId().equals(scope.getProject().getProjectId())) {
            throw new AppException("Scope item không thuộc dự án của task này", HttpStatus.BAD_REQUEST);
        }
        return scope;
    }

    private StaffMember resolveStaff(Integer staffId, Project project) {
        if (staffId == null) return null;
        StaffMember staff = staffRepo.findById(staffId)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự được giao", HttpStatus.NOT_FOUND));
        if (!assignmentRepo.existsTaskAssignableByProjectAndStaff(project.getProjectId(), staffId)) {
            throw new AppException("Chỉ được giao task cho nhân sự có allocation CONFIRMED/ACTIVE do TL đề xuất và PM duyệt trong dự án này", HttpStatus.CONFLICT);
        }
        return staff;
    }

    private TaskDto toDto(Task t) {
        return TaskDto.builder()
                .taskId(t.getTaskId())
                .projectId(t.getProject() != null ? t.getProject().getProjectId() : null)
                .projectName(t.getProject() != null ? t.getProject().getProjectName() : null)
                .title(t.getTitle())
                .description(t.getDescription())
                .status(t.getStatus())
                .assignedStaffId(t.getAssignedStaff() != null ? t.getAssignedStaff().getStaffId() : null)
                .assignedStaffName(t.getAssignedStaff() != null ? t.getAssignedStaff().getFullName() : null)
                .milestoneId(t.getMilestone() != null ? t.getMilestone().getMilestoneId() : null)
                .milestoneName(t.getMilestone() != null ? t.getMilestone().getName() : null)
                .scopeId(t.getScope() != null ? t.getScope().getScopeId() : null)
                .scopeDescription(t.getScope() != null ? t.getScope().getDescription() : null)
                .reviewNote(t.getReviewNote())
                .azureWorkItemId(t.getAzureWorkItemId())
                .azureSyncStatus(t.getAzureSyncStatus())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
