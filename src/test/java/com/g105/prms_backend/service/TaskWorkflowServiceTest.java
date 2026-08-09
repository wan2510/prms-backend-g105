package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.task.MyTaskDto;
import com.g105.prms_backend.model.dto.task.ReviewTaskRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.TaskWorkflowRepository;

/**
 * Unit test cho {@link TaskWorkflowService} — luồng Staff nhận/nộp task, PM
 * duyệt/từ chối. Mỗi thao tác đổi trạng thái đều gọi
 * {@code taskService.syncStatusToAzure(t)} — chỉ verify được GỌI, không test
 * lại hành vi bên trong (đã phủ ở TaskServiceTest, service đó độc lập).
 */
@ExtendWith(MockitoExtension.class)
class TaskWorkflowServiceTest {

    @Mock private TaskWorkflowRepository taskRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private TaskService taskService;
    @Mock private AssignmentRepository assignmentRepo;

    private TaskWorkflowService service;

    private static final Integer STAFF_ID = 10;
    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new TaskWorkflowService(taskRepo, currentUser, taskService, assignmentRepo);
    }

    private StaffMember staff() {
        return StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build();
    }

    private StaffMember pm() {
        return StaffMember.builder().staffId(PM_STAFF_ID).fullName("PM Tran").build();
    }

    @Nested
    class ListMyTasksAndByStaff {

        @Test
        void listMyTasks_returnsTasksAssignedToCurrentStaff() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(taskRepo.findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(STAFF_ID))
                .thenReturn(List.of(Task.builder().taskId(1L).build()));

            List<MyTaskDto> result = service.listMyTasks();

            assertThat(result).hasSize(1);
        }

        @Test
        void listByStaff_doesNotUseCurrentUser() {
            // Dùng khi RM duyệt đơn nghỉ phép -> xem task của NGƯỜI KHÁC, không phải
            // người đang login, nên KHÔNG được đụng tới currentUser.
            when(taskRepo.findByAssignedStaff_StaffIdAndDeletedFalseOrderByCreatedAtDesc(99))
                .thenReturn(Collections.emptyList());

            List<MyTaskDto> result = service.listByStaff(99);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class AcceptTask {

        @Test
        void whenNotAssignedToMe_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L)
                .assignedStaff(StaffMember.builder().staffId(999).build())
                .status("PENDING").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.acceptTask(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(taskRepo, never()).save(any());
        }

        @Test
        void whenNotPending_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L).assignedStaff(staff()).status("RECEIVED").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.acceptTask(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenValid_setsReceivedAndSyncsAzure() {
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L).assignedStaff(staff()).status("PENDING").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            MyTaskDto dto = service.acceptTask(1L);

            assertThat(dto.getStatus()).isEqualTo("RECEIVED");
            verify(taskService).syncStatusToAzure(t);
        }

        @Test
        void whenTaskDeleted_throwsNotFound() {
            when(taskRepo.findById(1L)).thenReturn(Optional.of(
                Task.builder().taskId(1L).deleted(true).build()));

            assertThatThrownBy(() -> service.acceptTask(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class ConfirmDone {

        @Test
        void whenNotAssignedToMe_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L)
                .assignedStaff(StaffMember.builder().staffId(999).build())
                .status("RECEIVED").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.confirmDone(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenStatusNotConfirmable_throwsConflict() {
            // SUBMITTED/FULFILLED/CANCELLED không nằm trong CONFIRMABLE.
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L).assignedStaff(staff()).status("SUBMITTED").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));

            assertThatThrownBy(() -> service.confirmDone(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenPending_canSubmitDirectly() {
            // CONFIRMABLE = {PENDING, RECEIVED, REQUESTING} -> nộp thẳng từ PENDING cũng hợp lệ.
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L).assignedStaff(staff()).status("PENDING").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            MyTaskDto dto = service.confirmDone(1L);

            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
        }

        @Test
        void whenResubmittingAfterReject_clearsReviewNote() {
            // REQUESTING (bị từ chối trước đó, còn reviewNote) -> nộp lại phải xoá note cũ.
            when(currentUser.getStaff()).thenReturn(staff());
            Task t = Task.builder().taskId(1L).assignedStaff(staff())
                .status("REQUESTING").reviewNote("Lý do từ chối cũ").build();
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            MyTaskDto dto = service.confirmDone(1L);

            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
            assertThat(dto.getReviewNote()).isNull();
            verify(taskService).syncStatusToAzure(t);
        }
    }

    @Nested
    class ListForReview {

        @Test
        void filtersByStatusIgnoreCase() {
            when(currentUser.getStaff()).thenReturn(pm());
            Task submitted = Task.builder().taskId(1L).status("SUBMITTED").build();
            Task pending = Task.builder().taskId(2L).status("PENDING").build();
            when(taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID))
                .thenReturn(List.of(submitted, pending));

            List<MyTaskDto> result = service.listForReview("submitted"); // chữ thường

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTaskId()).isEqualTo(1L);
        }

        @Test
        void whenStatusNullOrBlank_returnsAll() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(taskRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID))
                .thenReturn(List.of(
                    Task.builder().taskId(1L).status("SUBMITTED").build(),
                    Task.builder().taskId(2L).status("PENDING").build()));

            assertThat(service.listForReview(null)).hasSize(2);
        }
    }

    @Nested
    class Review {

        private Task submittedTaskOwnedByPm() {
            return Task.builder()
                .taskId(1L)
                .project(Project.builder().projectId(100L).ownerPm(pm()).build())
                .status("SUBMITTED")
                .build();
        }

        @Test
        void whenNotOwnerPm_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(submittedTaskOwnedByPm()));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.review(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenTaskNotSubmitted_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(pm());
            Task t = submittedTaskOwnedByPm();
            t.setStatus("RECEIVED");
            when(taskRepo.findById(1L)).thenReturn(Optional.of(t));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.review(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenApprove_setsFulfilledAndReleasesAllocations() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(submittedTaskOwnedByPm()));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("approve"); // chữ thường -> service tự uppercase

            MyTaskDto dto = service.review(1L, req);

            assertThat(dto.getStatus()).isEqualTo("FULFILLED");
            assertThat(dto.getReviewNote()).isNull();
            verify(assignmentRepo).releaseAllocationsByTask(1L);
        }

        @Test
        void whenRejectWithoutReason_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(submittedTaskOwnedByPm()));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("REJECT");
            req.setReason(""); // blank

            assertThatThrownBy(() -> service.review(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(taskRepo, never()).save(any());
            verify(assignmentRepo, never()).releaseAllocationsByTask(any());
        }

        @Test
        void whenRejectWithReason_setsRequestingWithNote() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(submittedTaskOwnedByPm()));
            when(taskRepo.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("REJECT");
            req.setReason("Chưa đúng yêu cầu");

            MyTaskDto dto = service.review(1L, req);

            assertThat(dto.getStatus()).isEqualTo("REQUESTING");
            assertThat(dto.getReviewNote()).isEqualTo("Chưa đúng yêu cầu");
            verify(assignmentRepo, never()).releaseAllocationsByTask(any());
        }

        @Test
        void whenDecisionInvalid_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(taskRepo.findById(1L)).thenReturn(Optional.of(submittedTaskOwnedByPm()));

            ReviewTaskRequest req = new ReviewTaskRequest();
            req.setDecision("KHONG_HOP_LE");

            assertThatThrownBy(() -> service.review(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }
}
