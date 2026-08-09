package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.project.CreateProjectRequest;
import com.g105.prms_backend.model.dto.project.ProjectDto;
import com.g105.prms_backend.model.dto.project.UpdateProjectRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.ProjectRepository;

/**
 * Unit test cho {@link ProjectService}. Trọng tâm: PM chỉ thao tác dự án
 * mình sở hữu, và luồng đồng bộ Azure DevOps KHÔNG được chặn việc tạo dự án
 * PRMS khi Azure lỗi (cùng nguyên tắc GBR-08 đã gặp ở TaskService).
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock private ProjectRepository projectRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private AzureDevOpsClient azureClient;

    private ProjectService service;

    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new ProjectService(projectRepo, currentUser, azureClient);
    }

    private StaffMember pm() {
        return StaffMember.builder().staffId(PM_STAFF_ID).fullName("PM Nguyen").build();
    }

    private Project ownedProject() {
        return Project.builder()
            .projectId(100L).projectName("Dự án X").ownerPm(pm())
            .status("ACTIVE").deleted(false).build();
    }

    private CreateProjectRequest validCreateReq() {
        CreateProjectRequest req = new CreateProjectRequest();
        req.setProjectName("Dự án mới");
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 12, 31));
        req.setCreateAzureProject(false); // mặc định tắt Azure cho các test không liên quan
        return req;
    }

    @Nested
    class ListMine {

        @Test
        void asDirector_seesAllProjects() {
            when(currentUser.hasRole("DIRECTOR")).thenReturn(true);
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(ownedProject()));

            List<ProjectDto> result = service.listMine();

            assertThat(result).hasSize(1);
            verify(projectRepo, never()).findByOwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(any());
        }

        @Test
        void asPm_seesOnlyOwnProjects() {
            when(currentUser.hasRole("DIRECTOR")).thenReturn(false);
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.findByOwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID))
                .thenReturn(List.of(ownedProject()));

            List<ProjectDto> result = service.listMine();

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class Get {

        @Test
        void whenNotOwner_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.get(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenDeleted_throwsNotFound() {
            Project deleted = ownedProject();
            deleted.setDeleted(true);
            when(projectRepo.findById(100L)).thenReturn(Optional.of(deleted));

            assertThatThrownBy(() -> service.get(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class Create {

        @Test
        void whenEndDateBeforeStartDate_throwsBadRequest() {
            CreateProjectRequest req = validCreateReq();
            req.setStartDate(LocalDate.of(2026, 12, 1));
            req.setEndDate(LocalDate.of(2026, 1, 1));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(projectRepo, never()).save(any());
        }

        @Test
        void whenStatusMissing_defaultsToActive() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            ProjectDto dto = service.create(validCreateReq());

            assertThat(dto.getStatus()).isEqualTo("ACTIVE");
        }

        @Test
        void whenStatusInvalid_throwsBadRequest() {
            CreateProjectRequest req = validCreateReq();
            req.setStatus("HOAN_THANH"); // không nằm trong VALID_STATUS

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(projectRepo, never()).save(any());
        }

        @Test
        void whenAzureProjectIdProvided_doesNotCallAzureApi() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateProjectRequest req = validCreateReq();
            req.setAzureDevopsProjectId("existing-azure-id");
            req.setCreateAzureProject(true); // dù bật, đã có sẵn ID thì không tạo mới

            ProjectDto dto = service.create(req);

            assertThat(dto.getAzureDevopsProjectId()).isEqualTo("existing-azure-id");
            verify(azureClient, never()).createProject(any(), any());
        }

        @Test
        void whenAzureNotConfigured_skipsAzureCreation() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(azureClient.isConfigured()).thenReturn(false);
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateProjectRequest req = validCreateReq();
            req.setCreateAzureProject(true);

            ProjectDto dto = service.create(req);

            assertThat(dto.getAzureDevopsProjectId()).isNull();
            assertThat(dto.getAzureSyncNote()).isNull();
        }

        @Test
        void whenAzureConfiguredAndWanted_createsAzureProject() {
            when(currentUser.getStaff()).thenReturn(pm());
            when(azureClient.isConfigured()).thenReturn(true);
            when(azureClient.createProject("Dự án mới", null)).thenReturn("new-azure-id");
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateProjectRequest req = validCreateReq();
            req.setCreateAzureProject(true);

            ProjectDto dto = service.create(req);

            assertThat(dto.getAzureDevopsProjectId()).isEqualTo("new-azure-id");
        }

        @Test
        void whenAzureCreationThrows_stillCreatesProjectWithNote() {
            // Cùng nguyên tắc GBR-08 đã gặp ở TaskService: lỗi Azure không chặn nghiệp vụ chính.
            when(currentUser.getStaff()).thenReturn(pm());
            when(azureClient.isConfigured()).thenReturn(true);
            when(azureClient.createProject("Dự án mới", null))
                .thenThrow(new RuntimeException("PAT hết hạn"));
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateProjectRequest req = validCreateReq();
            req.setCreateAzureProject(true);

            ProjectDto dto = service.create(req);

            assertThat(dto.getAzureDevopsProjectId()).isNull();
            assertThat(dto.getAzureSyncNote()).contains("Tạo project Azure thất bại");
        }

        @Test
        void whenCreateAzureProjectNull_defaultsToWantingAzure() {
            // createAzureProject không set (null) -> mặc định BẬT, không phải tắt.
            when(currentUser.getStaff()).thenReturn(pm());
            when(azureClient.isConfigured()).thenReturn(true);
            when(azureClient.createProject(any(), any())).thenReturn("azure-id");
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateProjectRequest req = validCreateReq();
            req.setCreateAzureProject(null);

            ProjectDto dto = service.create(req);

            assertThat(dto.getAzureDevopsProjectId()).isEqualTo("azure-id");
        }
    }

    @Nested
    class Update {

        @Test
        void whenNotOwner_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.update(100L, new UpdateProjectRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenOnlyEndDateProvided_validatesAgainstExistingStartDate() {
            Project existing = ownedProject();
            existing.setStartDate(LocalDate.of(2026, 6, 1));
            when(projectRepo.findById(100L)).thenReturn(Optional.of(existing));
            when(currentUser.getStaff()).thenReturn(pm());

            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setEndDate(LocalDate.of(2026, 1, 1)); // trước startDate hiện có

            assertThatThrownBy(() -> service.update(100L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenProjectNameBlank_keepsExistingName() {
            Project existing = ownedProject();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(existing));
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setProjectName("   "); // blank -> bị bỏ qua, giữ tên cũ

            ProjectDto dto = service.update(100L, req);

            assertThat(dto.getProjectName()).isEqualTo("Dự án X");
        }

        @Test
        void whenAzureIdSetToBlank_clearsToNull() {
            Project existing = ownedProject();
            existing.setAzureDevopsProjectId("old-id");
            when(projectRepo.findById(100L)).thenReturn(Optional.of(existing));
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setAzureDevopsProjectId("   "); // gửi chuỗi trắng để xoá liên kết

            ProjectDto dto = service.update(100L, req);

            assertThat(dto.getAzureDevopsProjectId()).isNull();
        }

        @Test
        void whenValid_updatesStatus() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateProjectRequest req = new UpdateProjectRequest();
            req.setStatus("fulfilled"); // chữ thường -> service tự uppercase

            ProjectDto dto = service.update(100L, req);

            assertThat(dto.getStatus()).isEqualTo("FULFILLED");
        }
    }

    @Nested
    class Delete {

        @Test
        void whenOwned_setsDeletedTrue() {
            Project project = ownedProject();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(currentUser.getStaff()).thenReturn(pm());
            when(projectRepo.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

            service.delete(100L);

            assertThat(project.isDeleted()).isTrue();
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.delete(100L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(projectRepo, never()).save(any());
        }
    }
}
