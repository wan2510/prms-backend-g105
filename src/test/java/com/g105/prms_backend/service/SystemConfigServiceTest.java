package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.admin.SaveSystemConfigRequest;
import com.g105.prms_backend.model.dto.admin.SystemConfigDto;
import com.g105.prms_backend.model.dto.admin.TestConnectionRequest;
import com.g105.prms_backend.model.dto.task.TaskDto;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.SystemConfig;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.SystemConfigRepository;
import com.g105.prms_backend.repository.TaskRepository;

/**
 * Unit test cho {@link SystemConfigService} — SCR-53, cấu hình Azure DevOps.
 * Trọng tâm bảo mật: PAT KHÔNG BAO GIỜ trả plaintext qua toDto()/audit log —
 * chỉ mask 4 ký tự cuối. Cũng test kỹ luồng manualSync() tổng hợp trạng thái
 * SUCCESS/PARTIAL/FAILED khi đồng bộ nhiều project, lỗi 1 project không chặn
 * các project khác (best-effort).
 */
@ExtendWith(MockitoExtension.class)
class SystemConfigServiceTest {

    @Mock private SystemConfigRepository configRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private TaskRepository taskRepo;
    @Mock private TaskService taskService;
    @Mock private AzureDevOpsClient azure;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private SystemConfigService service;

    @BeforeEach
    void setUp() {
        service = new SystemConfigService(configRepo, projectRepo, taskRepo, taskService, azure, currentUser, audit);
    }

    private UserAccount adminAccount() {
        return UserAccount.builder().userId(1).username("admin1").build();
    }

    @Nested
    class Get {

        @Test
        void whenNoConfigYet_returnsDtoWithNullsButStillReportsAzureClientState() {
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(azure.isConfigured()).thenReturn(false);
            when(azure.configSource()).thenReturn("NONE");

            SystemConfigDto dto = service.get();

            assertThat(dto.getOrganization()).isNull();
            assertThat(dto.getPatMasked()).isNull();
            assertThat(dto.isPatSet()).isFalse();
            assertThat(dto.isConfigured()).isFalse();
        }

        @Test
        void patNeverReturnedAsPlaintext_onlyMaskedTail() {
            SystemConfig cfg = SystemConfig.builder().configId(1).organization("MyOrg")
                .patToken("abcd1234efgh5678").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(cfg));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SystemConfigDto dto = service.get();

            assertThat(dto.getPatMasked()).isEqualTo("••••••••5678");
            assertThat(dto.getPatMasked()).doesNotContain("abcd1234");
            assertThat(dto.isPatSet()).isTrue();
        }

        @Test
        void whenPatBlank_maskReturnsNull() {
            SystemConfig cfg = SystemConfig.builder().configId(1).patToken("").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(cfg));
            when(azure.isConfigured()).thenReturn(false);
            when(azure.configSource()).thenReturn("NONE");

            SystemConfigDto dto = service.get();

            assertThat(dto.getPatMasked()).isNull();
            assertThat(dto.isPatSet()).isFalse();
        }
    }

    @Nested
    class Save {

        @Test
        void whenPatBlank_keepsExistingToken() {
            SystemConfig existing = SystemConfig.builder().configId(1)
                .organization("OldOrg").patToken("old-token-123").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(existing));
            when(currentUser.getAccount()).thenReturn(adminAccount());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("NewOrg");
            req.setPat(""); // trống -> giữ nguyên token cũ

            service.save(req);

            assertThat(existing.getPatToken()).isEqualTo("old-token-123");
            assertThat(existing.getOrganization()).isEqualTo("NewOrg");
        }

        @Test
        void whenPatProvided_updatesTokenTrimmed() {
            SystemConfig existing = SystemConfig.builder().configId(1).organization("Org").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(existing));
            when(currentUser.getAccount()).thenReturn(adminAccount());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("Org");
            req.setPat("  new-token-xyz  ");

            service.save(req);

            assertThat(existing.getPatToken()).isEqualTo("new-token-xyz");
        }

        @Test
        void auditLog_neverContainsPatValue() {
            SystemConfig existing = SystemConfig.builder().configId(1).build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(existing));
            when(currentUser.getAccount()).thenReturn(adminAccount());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("Org");
            req.setPat("super-secret-pat-value");

            service.save(req);

            var captor = org.mockito.ArgumentCaptor.forClass(String.class);
            verify(audit).log(any(), org.mockito.ArgumentMatchers.eq("SystemConfig"), any(),
                org.mockito.ArgumentMatchers.eq("UPDATE"), any(), captor.capture());
            assertThat(captor.getValue())
                .doesNotContain("super-secret-pat-value")
                .contains("patChanged\":true");
        }

        @Test
        void whenNoConfigExistsYet_createsNew() {
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(currentUser.getAccount()).thenReturn(adminAccount());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(false);
            when(azure.configSource()).thenReturn("NONE");

            SaveSystemConfigRequest req = new SaveSystemConfigRequest();
            req.setOrganization("FirstOrg");

            SystemConfigDto dto = service.save(req);

            assertThat(dto.getOrganization()).isEqualTo("FirstOrg");
        }
    }

    @Nested
    class TestConnection {

        @Test
        void returnsSuccessWithProjectCount() {
            when(azure.testConnection("MyOrg", "some-pat")).thenReturn(5);

            TestConnectionRequest req = new TestConnectionRequest();
            req.setOrganization("MyOrg");
            req.setPat("some-pat");

            Map<String, Object> result = service.testConnection(req);

            assertThat(result.get("success")).isEqualTo(true);
            assertThat(result.get("projectCount")).isEqualTo(5);
        }

        @Test
        void whenReqNull_passesNullsToAzureClient() {
            when(azure.testConnection(null, null)).thenReturn(0);

            Map<String, Object> result = service.testConnection(null);

            assertThat(result.get("projectCount")).isEqualTo(0);
        }
    }

    @Nested
    class ManualSync {

        private Project linkedProject(long id, String name) {
            return Project.builder().projectId(id).projectName(name).azureDevopsProjectId("azure-" + id).build();
        }

        @Test
        void whenNoLinkedProjects_statusSuccess() {
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(false);
            when(azure.configSource()).thenReturn("NONE");

            SystemConfigDto dto = service.manualSync();

            assertThat(dto.getLastSyncStatus()).isEqualTo("SUCCESS");
        }

        @Test
        void whenAllProjectsSucceed_statusSuccess() {
            Project p1 = linkedProject(1, "P1");
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(p1));
            when(taskService.importForProject(p1)).thenReturn(List.of(TaskDto.builder().taskId(1L).build()));
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SystemConfigDto dto = service.manualSync();

            assertThat(dto.getLastSyncStatus()).isEqualTo("SUCCESS");
            assertThat(dto.getLastSyncMessage()).contains("1/1 project").contains("1 work item");
        }

        @Test
        void whenOneOfTwoFails_statusPartialAndOtherStillProcessed() {
            Project p1 = linkedProject(1, "P1");
            Project p2 = linkedProject(2, "P2");
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(p1, p2));
            when(taskService.importForProject(p1)).thenThrow(new RuntimeException("Azure timeout"));
            when(taskService.importForProject(p2)).thenReturn(List.of(TaskDto.builder().taskId(1L).build()));
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SystemConfigDto dto = service.manualSync();

            assertThat(dto.getLastSyncStatus()).isEqualTo("PARTIAL");
            assertThat(dto.getLastSyncMessage()).contains("[P1]").contains("Azure timeout");
        }

        @Test
        void whenAllProjectsFail_statusFailed() {
            Project p1 = linkedProject(1, "P1");
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(p1));
            when(taskService.importForProject(p1)).thenThrow(new RuntimeException("Lỗi kết nối"));
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.configSource()).thenReturn("DATABASE");

            SystemConfigDto dto = service.manualSync();

            assertThat(dto.getLastSyncStatus()).isEqualTo("FAILED");
            // Lỗi phải kích hoạt audit log SYNC_ERROR.
            verify(audit).log(any(), org.mockito.ArgumentMatchers.eq("SystemConfig"), any(),
                org.mockito.ArgumentMatchers.eq("SYNC_ERROR"), any(), any());
        }

        @Test
        void whenNoFailures_doesNotWriteAuditLog() {
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
            when(configRepo.save(any(SystemConfig.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(false);
            when(azure.configSource()).thenReturn("NONE");

            service.manualSync();

            verify(audit, never()).log(any(), any(), any(), any(), any(), any());
        }
    }

    @Nested
    class SyncedItemsAndMappings {

        @Test
        void syncedItems_mapsTaskFieldsCorrectly() {
            var task = com.g105.prms_backend.model.entity.Task.builder()
                .taskId(1L).title("Task A").azureWorkItemId(999L)
                .project(Project.builder().projectId(1L).projectName("P1").build())
                .build();
            when(taskRepo.findByAzureWorkItemIdNotNullAndDeletedFalseOrderByUpdatedAtDesc())
                .thenReturn(List.of(task));

            List<Map<String, Object>> result = service.syncedItems();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).get("azureWorkItemId")).isEqualTo(999L);
        }

        @Test
        void projectMappings_includesOwnerPmName() {
            Project p = Project.builder().projectId(1L).projectName("P1")
                .ownerPm(StaffMember.builder().staffId(1).fullName("PM A").build()).build();
            when(projectRepo.findByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(p));

            List<Map<String, Object>> result = service.projectMappings();

            assertThat(result.get(0).get("ownerPmName")).isEqualTo("PM A");
        }
    }
}
