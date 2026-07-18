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
import com.g105.prms_backend.model.dto.task.UpdateTaskRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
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
    private final StaffMemberRepository staffRepo;
    private final CurrentUserService currentUser;
    private final AzureDevOpsClient azure;

    // ── đọc ─────────────────────────────────────────────────────────────

    public List<TaskDto> list(Long projectId) {
        Integer me = currentUser.getStaff().getStaffId();
        List<Task> tasks = (projectId != null)
                ? taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(projectId)
                : taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me);
        // Chỉ trả task thuộc dự án PM sở hữu (khi lọc theo projectId cũng phải kiểm tra)
        return tasks.stream()
                .filter(t -> t.getProject() != null && t.getProject().getOwnerPm() != null
                        && me.equals(t.getProject().getOwnerPm().getStaffId()))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    // ── tạo ─────────────────────────────────────────────────────────────

    @Transactional
    public TaskDto create(CreateTaskRequest req) {
        Project project = requireOwnedProject(req.getProjectId());

        Task task = Task.builder()
                .project(project)
                .assignedStaff(resolveStaff(req.getAssignedStaffId()))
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
        if (req.getStatus() != null) task.setStatus(normalizeStatus(req.getStatus()));
        if (req.getAssignedStaffId() != null) task.setAssignedStaff(resolveStaff(req.getAssignedStaffId()));

        if (req.isSyncToAzure() && task.getAzureWorkItemId() != null) {
            pushToAzureSafe(task, /* create */ false);
        }
        return toDto(taskRepo.save(task));
    }

    @Transactional
    public TaskDto updateStatus(Long id, String status) {
        Task task = requireOwnedTask(id);
        task.setStatus(normalizeStatus(status));
        if (task.getAzureWorkItemId() != null) {
            pushToAzureSafe(task, false);
        }
        return toDto(taskRepo.save(task));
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
        if (!azure.isConfigured()) {
            throw new AppException("Azure DevOps chưa được cấu hình.", HttpStatus.SERVICE_UNAVAILABLE);
        }
        String azureProjectId = project.getAzureDevopsProjectId();
        if (azureProjectId == null || azureProjectId.isBlank()) {
            throw new AppException("Dự án chưa liên kết Azure Project Id — hãy điền ở màn Projects của tôi.",
                    HttpStatus.BAD_REQUEST);
        }

        var existing = taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(projectId);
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
            result.add(toDto(taskRepo.save(task)));
        }
        return result;
    }

    private String prmsStatusFromAzure(String state) {
        if (state == null) return "TODO";
        String s = state.trim().toLowerCase();
        if (s.equals("doing") || s.equals("active") || s.equals("in progress")) return "DOING";
        if (s.equals("done") || s.equals("closed") || s.equals("completed") || s.equals("resolved")) return "DONE";
        return "TODO";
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
            case "DOING" -> "Doing";
            case "DONE" -> "Done";
            default -> "To Do";
        };
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "TODO";
        String s = status.trim().toUpperCase();
        return switch (s) {
            case "TODO", "DOING", "DONE" -> s;
            default -> throw new AppException("Trạng thái task không hợp lệ (TODO/DOING/DONE)", HttpStatus.BAD_REQUEST);
        };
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

    private StaffMember resolveStaff(Integer staffId) {
        if (staffId == null) return null;
        return staffRepo.findById(staffId)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự được giao", HttpStatus.NOT_FOUND));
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
                .azureWorkItemId(t.getAzureWorkItemId())
                .azureSyncStatus(t.getAzureSyncStatus())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
