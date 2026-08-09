package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemDto;
import com.g105.prms_backend.model.dto.task.CreateTaskRequest;
import com.g105.prms_backend.model.dto.task.TaskDto;
import com.g105.prms_backend.model.dto.task.UpdateTaskRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

/**
 * Unit test cho {@link TaskService}. Đây là service tích hợp Azure DevOps —
 * hầu hết test giữ {@code azure.isConfigured() == false} (mặc định Mockito
 * cho boolean) để tập trung vào logic PRMS thuần, chỉ bật cấu hình Azure ở
 * nhóm test dành riêng cho sync/import.
 */
@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock private TaskRepository taskRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private MilestoneRepository milestoneRepo;
    @Mock private ProjectScopeRepository scopeRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private AzureDevOpsClient azure;
    @Mock private WorkingDayService workingDayService;
    @Mock private EffortCalculationService effortCalc;

    private TaskService service;

    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new TaskService(taskRepo, projectRepo, milestoneRepo, scopeRepo,
            assignmentRepo, staffRepo, currentUser, azure, workingDayService, effortCalc);
        // toDto() luôn gọi effortCalc — stub chung, lenient vì không phải test nào
        // cũng quan tâm giá trị trả về cụ thể.
        lenient().when(effortCalc.effortPercentOf(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(effortCalc.forDisplay(any())).thenReturn(BigDecimal.ZERO);
    }

    private StaffMember pmStaff() {
        return StaffMember.builder().staffId(PM_STAFF_ID).fullName("PM Nguyen").build();
    }

    private Project ownedProject() {
        return Project.builder().projectId(100L).projectName("Dự án X").ownerPm(pmStaff()).build();
    }

    @Nested
    class ListTasks {

        @Test
        void asDirector_seesAllTasksAcrossAllProjects() {
            when(currentUser.hasRole("DIRECTOR")).thenReturn(true);
            when(taskRepo.findByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(Task.builder().taskId(1L).build()));

            List<TaskDto> result = service.list(null, null);

            assertThat(result).hasSize(1);
            verify(taskRepo, never()).findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(any());
        }

        @Test
        void asPm_onlySeesOwnProjectTasks() {
            when(currentUser.hasRole("DIRECTOR")).thenReturn(false);
            when(currentUser.getStaff()).thenReturn(pmStaff());

            Task mine = Task.builder().taskId(1L).project(ownedProject()).build();
            Task others = Task.builder().taskId(2L)
                .project(Project.builder().projectId(200L)
                    .ownerPm(StaffMember.builder().staffId(999).build()).build())
                .build();
            when(taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID))
                .thenReturn(List.of(mine));

            List<TaskDto> result = service.list(null, null);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTaskId()).isEqualTo(1L);
        }

        @Test
        void filtersBymilestoneIdWhenProvided() {
            when(currentUser.hasRole("DIRECTOR")).thenReturn(true);
            var m1 = com.g105.prms_backend.model.entity.Milestone.builder().milestoneId(10L).build();
            Task withMilestone = Task.builder().taskId(1L).milestone(m1).build();
            Task withoutMilestone = Task.builder().taskId(2L).build();
            when(taskRepo.findByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(withMilestone, withoutMilestone));

            List<TaskDto> result = service.list(null, 10L);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTaskId()).isEqualTo(1L);
        }
    }

    @Nested
    class Create {

        private CreateTaskRequest validReq() {
            CreateTaskRequest req = new CreateTaskRequest();
            req.setProjectId(100L);
            req.setTitle("Task mới");
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setDueDate(LocalDate.of(2026, 2, 10));
            req.setPlannedHours(new BigDecimal("40"));
            return req;
        }

        @Test
        void whenNotOwnerPm_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.create(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenDueDateBeforeStartDate_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            CreateTaskRequest req = validReq();
            req.setStartDate(LocalDate.of(2026, 2, 10));
            req.setDueDate(LocalDate.of(2026, 2, 1));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(taskRepo, never()).save(any());
        }

        @Test
        void whenScheduleHasNoWorkingDay_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(false);

            assertThatThrownBy(() -> service.create(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenValid_savesWithPendingStatusAndNotSyncedAzure() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> {
                Task t = inv.getArgument(0);
                t.setTaskId(1L);
                return t;
            });

            TaskDto dto = service.create(validReq());

            assertThat(dto.getTaskId()).isEqualTo(1L);
            assertThat(dto.getStatus()).isEqualTo("PENDING");
            verify(azure, never()).createWorkItem(any(), any(), any(), any());
        }

        @Test
        void whenInvalidStatusProvided_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);

            CreateTaskRequest req = validReq();
            req.setStatus("KHONG_HOP_LE");

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenSyncToAzureRequestedAndConfigured_createsWorkItem() {
            Project project = ownedProject();
            project.setAzureDevopsProjectId("azure-proj-1");
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(azure.isConfigured()).thenReturn(true);
            AzureWorkItemDto created = AzureWorkItemDto.builder().id(555L).build();
            when(azure.createWorkItem(anyString(), anyString(), anyString(), any())).thenReturn(created);
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateTaskRequest req = validReq();
            req.setSyncToAzure(true);

            TaskDto dto = service.create(req);

            assertThat(dto.getAzureWorkItemId()).isEqualTo(555L);
            assertThat(dto.getAzureSyncStatus()).isEqualTo("SYNCED");
        }

        @Test
        void whenAzureSyncThrows_setsFailedStatusWithoutBlockingCreate() {
            // GBR-08: lỗi sync KHÔNG được chặn nghiệp vụ chính.
            Project project = ownedProject();
            project.setAzureDevopsProjectId("azure-proj-1");
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(azure.isConfigured()).thenReturn(true);
            when(azure.createWorkItem(anyString(), anyString(), anyString(), any()))
                .thenThrow(new RuntimeException("Azure API lỗi"));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateTaskRequest req = validReq();
            req.setSyncToAzure(true);

            TaskDto dto = service.create(req);

            assertThat(dto.getAzureSyncStatus()).isEqualTo("FAILED");
            assertThat(dto.getTaskId()).isNull(); // task vẫn được tạo bình thường trong PRMS
        }
    }

    @Nested
    class Update {

        private Task existingTask() {
            return Task.builder()
                .taskId(1L).project(ownedProject())
                .title("Cũ").status("PENDING")
                .startDate(LocalDate.of(2026, 2, 1)).dueDate(LocalDate.of(2026, 2, 10))
                .plannedHours(new BigDecimal("40"))
                .deleted(false)
                .build();
        }

        @Test
        void whenTaskNotFound_throwsNotFound() {
            when(taskRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(1L, new UpdateTaskRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenNotOwnerPm_throwsForbidden() {
            when(taskRepo.findById(1L)).thenReturn(Optional.of(existingTask()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.update(1L, new UpdateTaskRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenAssignedStaffIdSetExplicitlyNull_unassignsStaff() {
            Task task = existingTask();
            task.setAssignedStaff(StaffMember.builder().staffId(50).build());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(task));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTaskRequest req = new UpdateTaskRequest();
            req.setAssignedStaffId(null); // gọi setter -> assignedStaffIdPresent = true

            TaskDto dto = service.update(1L, req);

            assertThat(dto.getAssignedStaffId()).isNull();
        }

        @Test
        void whenAssignedStaffIdFieldAbsent_keepsExistingStaff() {
            Task task = existingTask();
            task.setAssignedStaff(StaffMember.builder().staffId(50).fullName("Staff cũ").build());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(task));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTaskRequest req = new UpdateTaskRequest(); // không đụng tới assignedStaffId

            TaskDto dto = service.update(1L, req);

            assertThat(dto.getAssignedStaffId()).isEqualTo(50);
        }

        @Test
        void whenPlannedHoursBecomesNull_throwsBadRequest() {
            Task task = existingTask();
            task.setPlannedHours(null); // giả lập dữ liệu cũ thiếu giờ kế hoạch
            when(taskRepo.findById(1L)).thenReturn(Optional.of(task));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);

            UpdateTaskRequest req = new UpdateTaskRequest(); // không set plannedHours mới

            assertThatThrownBy(() -> service.update(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(taskRepo, never()).save(any());
        }

        @Test
        void whenValid_updatesTitleAndDescription() {
            when(taskRepo.findById(1L)).thenReturn(Optional.of(existingTask()));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(workingDayService.hasWorkingDay(any(), any())).thenReturn(true);
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTaskRequest req = new UpdateTaskRequest();
            req.setTitle("Tiêu đề mới");
            req.setDescription("Mô tả mới");

            TaskDto dto = service.update(1L, req);

            assertThat(dto.getTitle()).isEqualTo("Tiêu đề mới");
            assertThat(dto.getDescription()).isEqualTo("Mô tả mới");
        }
    }

    @Nested
    class Delete {

        @Test
        void whenOwned_setsDeletedFlagTrue() {
            Task task = Task.builder().taskId(1L).project(ownedProject()).deleted(false).build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(task));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            service.delete(1L);

            assertThat(task.isDeleted()).isTrue();
            verify(taskRepo).save(task);
        }

        @Test
        void whenAlreadyDeleted_throwsNotFound() {
            Task task = Task.builder().taskId(1L).deleted(true).build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(task));

            assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class SyncStatusToAzure {

        @Test
        void whenTaskNull_doesNothing() {
            service.syncStatusToAzure(null);
            verify(azure, never()).updateWorkItem(anyLong(), any(), any());
        }

        @Test
        void whenNoAzureWorkItemLinked_doesNothing() {
            Task task = Task.builder().taskId(1L).azureWorkItemId(null).build();
            service.syncStatusToAzure(task);
            verify(azure, never()).updateWorkItem(anyLong(), any(), any());
        }

        @Test
        void whenLinkedAndAzureNotConfigured_setsNotSyncedWithoutCallingUpdate() {
            Task task = Task.builder().taskId(1L).azureWorkItemId(999L)
                .project(ownedProject()).status("RECEIVED").build();
            when(azure.isConfigured()).thenReturn(false);

            service.syncStatusToAzure(task);

            assertThat(task.getAzureSyncStatus()).isEqualTo("NOT_SYNCED");
            verify(azure, never()).updateWorkItem(anyLong(), any(), any());
        }

        @Test
        void whenLinkedAndConfigured_callsUpdateWorkItem() {
            Project project = ownedProject();
            project.setAzureDevopsProjectId("azure-proj-1");
            Task task = Task.builder().taskId(1L).azureWorkItemId(999L)
                .project(project).status("RECEIVED").title("Task A").build();
            when(azure.isConfigured()).thenReturn(true);

            service.syncStatusToAzure(task);

            assertThat(task.getAzureSyncStatus()).isEqualTo("SYNCED");
            verify(azure).updateWorkItem(999L, "Task A", "Doing"); // RECEIVED -> "Doing"
        }
    }

    @Nested
    class ImportFromAzure {

        @Test
        void whenAzureNotConfigured_throwsServiceUnavailable() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(azure.isConfigured()).thenReturn(false);

            assertThatThrownBy(() -> service.importFromAzure(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void whenProjectNotLinkedToAzure_throwsBadRequest() {
            Project project = ownedProject(); // azureDevopsProjectId null
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(azure.isConfigured()).thenReturn(true);

            assertThatThrownBy(() -> service.importFromAzure(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenNewWorkItem_createsNewTask() {
            Project project = ownedProject();
            project.setAzureDevopsProjectId("azure-proj-1");
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(azure.isConfigured()).thenReturn(true);
            when(taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(100L))
                .thenReturn(Collections.emptyList());

            AzureWorkItemDto wi = AzureWorkItemDto.builder().id(1L).title("Work item mới").state("Doing").build();
            when(azure.listWorkItems("azure-proj-1")).thenReturn(List.of(wi));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            List<TaskDto> result = service.importFromAzure(100L);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getStatus()).isEqualTo("RECEIVED"); // "Doing" -> RECEIVED
            assertThat(result.get(0).getAzureWorkItemId()).isEqualTo(1L);
        }

        @Test
        void whenWorkItemDoneAndFulfilled_releasesAllocations() {
            Project project = ownedProject();
            project.setAzureDevopsProjectId("azure-proj-1");
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(azure.isConfigured()).thenReturn(true);
            when(taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(100L))
                .thenReturn(Collections.emptyList());

            AzureWorkItemDto wi = AzureWorkItemDto.builder().id(1L).title("Task xong").state("Done").build();
            when(azure.listWorkItems("azure-proj-1")).thenReturn(List.of(wi));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> {
                Task t = inv.getArgument(0);
                t.setTaskId(1L);
                return t;
            });

            service.importFromAzure(100L);

            verify(assignmentRepo).releaseAllocationsByTask(1L);
        }
    }
}
