package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.planning.CreateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.CreateScopeItemRequest;
import com.g105.prms_backend.model.dto.planning.MilestoneDto;
import com.g105.prms_backend.model.dto.planning.ScopeItemDto;
import com.g105.prms_backend.model.dto.planning.UpdateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.UpdateScopeItemRequest;
import com.g105.prms_backend.model.entity.Milestone;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectScope;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;

/**
 * Unit test cho {@link PlanningService} — UC-21 (Milestone) + UC-22 (Scope).
 * Trọng tâm: 2 tầng phân quyền khác nhau ({@code readableProject} cho Director
 * xem read-only mọi dự án + PM xem dự án mình, vs {@code ownedProject} chỉ PM
 * ghi được), và validate milestone phải nằm trong khung thời gian dự án.
 */
@ExtendWith(MockitoExtension.class)
class PlanningServiceTest {

    @Mock private MilestoneRepository milestoneRepo;
    @Mock private ProjectScopeRepository scopeRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private CurrentUserService currentUser;

    private PlanningService service;

    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new PlanningService(milestoneRepo, scopeRepo, projectRepo, currentUser);
    }

    private StaffMember pm() {
        return StaffMember.builder().staffId(PM_STAFF_ID).fullName("PM Nguyen").build();
    }

    private Project ownedProject() {
        return Project.builder()
            .projectId(100L).projectName("Dự án X").ownerPm(pm())
            .startDate(LocalDate.of(2026, 1, 1)).endDate(LocalDate.of(2026, 12, 31))
            .deleted(false).build();
    }

    @Nested
    class ListMilestones {

        @Test
        void asDirector_canReadAnyProject() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.hasRole("DIRECTOR")).thenReturn(true);
            when(milestoneRepo.findByProject_ProjectIdAndDeletedFalseOrderByStartDateAsc(100L))
                .thenReturn(Collections.emptyList());

            service.listMilestones(100L);

            verify(currentUser, never()).getStaff();
        }

        @Test
        void asPmNotOwning_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.hasRole("DIRECTOR")).thenReturn(false);
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.listMilestones(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenProjectDeleted_throwsNotFound() {
            Project deleted = ownedProject();
            deleted.setDeleted(true);
            when(projectRepo.findById(100L)).thenReturn(Optional.of(deleted));

            assertThatThrownBy(() -> service.listMilestones(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class CreateMilestone {

        private CreateMilestoneRequest validReq() {
            CreateMilestoneRequest req = new CreateMilestoneRequest();
            req.setProjectId(100L);
            req.setName("Milestone 1");
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            return req;
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.createMilestone(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(milestoneRepo, never()).save(any());
        }

        @Test
        void whenEndBeforeStart_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());

            CreateMilestoneRequest req = validReq();
            req.setStartDate(LocalDate.of(2026, 3, 1));
            req.setEndDate(LocalDate.of(2026, 2, 1));

            assertThatThrownBy(() -> service.createMilestone(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenOutsideProjectTimeline_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());

            CreateMilestoneRequest req = validReq();
            // Dự án chạy 2026-01-01 -> 2026-12-31; milestone vượt ra ngoài.
            req.setStartDate(LocalDate.of(2026, 12, 1));
            req.setEndDate(LocalDate.of(2027, 1, 15));

            assertThatThrownBy(() -> service.createMilestone(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenValid_savesWithPendingStatus() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(milestoneRepo.save(any(Milestone.class))).thenAnswer(inv -> inv.getArgument(0));

            MilestoneDto dto = service.createMilestone(validReq());

            assertThat(dto.getStatus()).isEqualTo("PENDING");
        }
    }

    @Nested
    class UpdateMilestone {

        private Milestone existingMilestone() {
            return Milestone.builder()
                .milestoneId(1L).project(ownedProject())
                .name("Cũ").status("PENDING")
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 3, 1))
                .deleted(false).build();
        }

        @Test
        void whenNotFound_throwsNotFound() {
            when(milestoneRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateMilestone(1L, new UpdateMilestoneRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenStatusInvalid_throwsBadRequest() {
            when(milestoneRepo.findById(1L)).thenReturn(Optional.of(existingMilestone()));
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());

            UpdateMilestoneRequest req = new UpdateMilestoneRequest();
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            req.setStatus("HOAN_THANH"); // không nằm trong VALID_STATUS

            assertThatThrownBy(() -> service.updateMilestone(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenStatusNull_defaultsToPending() {
            when(milestoneRepo.findById(1L)).thenReturn(Optional.of(existingMilestone()));
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(milestoneRepo.save(any(Milestone.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateMilestoneRequest req = new UpdateMilestoneRequest();
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            req.setStatus(null); // giữ nguyên logic controller: null -> không set status mới

            MilestoneDto dto = service.updateMilestone(1L, req);

            // status không bị đổi vì req.getStatus()==null -> "if (req.getStatus() != null)" bỏ qua.
            assertThat(dto.getStatus()).isEqualTo("PENDING");
        }

        @Test
        void whenValid_updatesNameAndStatus() {
            when(milestoneRepo.findById(1L)).thenReturn(Optional.of(existingMilestone()));
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(milestoneRepo.save(any(Milestone.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateMilestoneRequest req = new UpdateMilestoneRequest();
            req.setName("Tên mới");
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            req.setStatus("in_progress"); // chữ thường -> service tự uppercase

            MilestoneDto dto = service.updateMilestone(1L, req);

            assertThat(dto.getName()).isEqualTo("Tên mới");
            assertThat(dto.getStatus()).isEqualTo("IN_PROGRESS");
        }
    }

    @Nested
    class ScopeItems {

        @Test
        void create_whenNotOwner_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            CreateScopeItemRequest req = new CreateScopeItemRequest();
            req.setProjectId(100L);
            req.setDescription("Item A");

            assertThatThrownBy(() -> service.createScopeItem(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(scopeRepo, never()).save(any());
        }

        @Test
        void create_whenInScopeNull_treatedAsFalse() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(scopeRepo.save(any(ProjectScope.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateScopeItemRequest req = new CreateScopeItemRequest();
            req.setProjectId(100L);
            req.setDescription("Item A");
            req.setInScope(null);

            ScopeItemDto dto = service.createScopeItem(req);

            assertThat(dto.isInScope()).isFalse();
        }

        @Test
        void create_whenValid_savesWithInScopeTrue() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(scopeRepo.save(any(ProjectScope.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateScopeItemRequest req = new CreateScopeItemRequest();
            req.setProjectId(100L);
            req.setDescription("Item A");
            req.setInScope(true);

            ScopeItemDto dto = service.createScopeItem(req);

            assertThat(dto.isInScope()).isTrue();
        }

        @Test
        void update_whenNotFound_throwsNotFound() {
            when(scopeRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateScopeItem(1L, new UpdateScopeItemRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void update_whenValid_updatesDescriptionAndNotes() {
            ProjectScope existing = ProjectScope.builder()
                .scopeId(1L).project(ownedProject()).description("Cũ").inScope(true).deleted(false).build();
            when(scopeRepo.findById(1L)).thenReturn(Optional.of(existing));
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(scopeRepo.save(any(ProjectScope.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateScopeItemRequest req = new UpdateScopeItemRequest();
            req.setDescription("Mới");
            req.setInScope(false);
            req.setNotes("Ghi chú thêm");

            ScopeItemDto dto = service.updateScopeItem(1L, req);

            assertThat(dto.getDescription()).isEqualTo("Mới");
            assertThat(dto.isInScope()).isFalse();
            assertThat(dto.getNotes()).isEqualTo("Ghi chú thêm");
        }
    }
}
