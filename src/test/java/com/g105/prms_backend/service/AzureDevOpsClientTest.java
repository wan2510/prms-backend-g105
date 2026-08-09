package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.entity.SystemConfig;
import com.g105.prms_backend.repository.SystemConfigRepository;

/**
 * Unit test cho {@link AzureDevOpsClient}. QUAN TRỌNG: class này tự tạo
 * {@code java.net.http.HttpClient} bên trong field, không inject qua
 * constructor — nên KHÔNG mock được các cuộc gọi HTTP thật (listProjects,
 * createWorkItem...) bằng Mockito thông thường. Test chỉ tập trung vào 2
 * phần logic thuần, không cần network:
 * <ol>
 *   <li>Độ ưu tiên cấu hình: DB (System Config Admin nhập) > properties file.</li>
 *   <li>Mọi method public đều gọi {@code requireConfigured()}/validate
 *       TRƯỚC khi chạm tới HTTP — các nhánh chặn sớm này test được vì
 *       exception ném ra trước khi cần gọi mạng thật.</li>
 * </ol>
 * Phần gọi HTTP thành công thực sự nên để cho Integration test đảm nhiệm.
 */
@ExtendWith(MockitoExtension.class)
class AzureDevOpsClientTest {

    @Mock private SystemConfigRepository configRepo;

    private AzureDevOpsClient client;

    @BeforeEach
    void setUp() {
        client = new AzureDevOpsClient(configRepo);
    }

    private void setProperties(String org, String pat, String apiVersion) {
        ReflectionTestUtils.setField(client, "organization", org);
        ReflectionTestUtils.setField(client, "pat", pat);
        ReflectionTestUtils.setField(client, "apiVersion", apiVersion);
    }

    @Nested
    class ConfigPriority {

        @Test
        void whenDbConfigHasValues_prefersDbOverProperties() {
            setProperties("props-org", "props-pat", "7.0");
            SystemConfig db = SystemConfig.builder().configId(1)
                .organization("db-org").patToken("db-pat").apiVersion("7.1").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(db));

            assertThat(client.effectiveOrganization()).isEqualTo("db-org");
        }

        @Test
        void whenDbConfigBlank_fallsBackToProperties() {
            setProperties("props-org", "props-pat", "7.0");
            SystemConfig db = SystemConfig.builder().configId(1)
                .organization("").patToken("").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(db));

            assertThat(client.effectiveOrganization()).isEqualTo("props-org");
        }

        @Test
        void whenNoDbConfigRow_fallsBackToProperties() {
            setProperties("props-org", "props-pat", "7.0");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            assertThat(client.effectiveOrganization()).isEqualTo("props-org");
        }

        @Test
        void whenRepoThrows_fallsBackToPropertiesGracefully() {
            // Bảng system_config chưa tồn tại ở lần chạy đầu (trước khi ddl-auto tạo)
            // -> phải fallback an toàn, không được ném lỗi ra ngoài.
            setProperties("props-org", "props-pat", "7.0");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenThrow(new RuntimeException("table not found"));

            assertThat(client.effectiveOrganization()).isEqualTo("props-org");
        }
    }

    @Nested
    class ConfigSourceAndIsConfigured {

        @Test
        void whenNeitherDbNorPropertiesSet_configSourceIsNone() {
            setProperties("", "", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            assertThat(client.configSource()).isEqualTo("NONE");
            assertThat(client.isConfigured()).isFalse();
        }

        @Test
        void whenOnlyPropertiesSet_configSourceIsProperties() {
            setProperties("props-org", "props-pat", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            assertThat(client.configSource()).isEqualTo("PROPERTIES");
            assertThat(client.isConfigured()).isTrue();
        }

        @Test
        void whenDbHasBothOrgAndPat_configSourceIsDatabase() {
            setProperties("", "", "7.1");
            SystemConfig db = SystemConfig.builder().configId(1)
                .organization("db-org").patToken("db-pat").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(db));

            assertThat(client.configSource()).isEqualTo("DATABASE");
        }

        @Test
        void whenDbHasOnlyOrgNotPat_notCountedAsDatabaseSource() {
            // configSource() yêu cầu CẢ org lẫn pat trong DB mới tính DATABASE,
            // thiếu 1 trong 2 thì rơi về kiểm tra properties.
            setProperties("props-org", "props-pat", "7.1");
            SystemConfig db = SystemConfig.builder().configId(1)
                .organization("db-org").patToken("").build();
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.of(db));

            assertThat(client.configSource()).isEqualTo("PROPERTIES");
        }
    }

    @Nested
    class RequireConfiguredGuards {

        @BeforeEach
        void notConfigured() {
            setProperties("", "", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
        }

        @Test
        void listProjects_whenNotConfigured_throwsServiceUnavailable() {
            assertThatThrownBy(() -> client.listProjects())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void listWorkItems_whenNotConfigured_throwsServiceUnavailable() {
            assertThatThrownBy(() -> client.listWorkItems("MyProject"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void createWorkItem_whenNotConfigured_throwsServiceUnavailable() {
            assertThatThrownBy(() -> client.createWorkItem("MyProject", "Task", "Title", "Desc"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void updateWorkItem_whenNotConfigured_throwsServiceUnavailable() {
            assertThatThrownBy(() -> client.updateWorkItem(1L, "Title", "Doing"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void createProject_whenNotConfigured_throwsServiceUnavailable() {
            assertThatThrownBy(() -> client.createProject("New Project", "desc"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Nested
    class TestConnectionValidation {

        @Test
        void whenNoOrgOrPatAvailable_throwsBadRequest() {
            setProperties("", "", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> client.testConnection(null, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenOnlyOrgGivenWithoutPat_throwsBadRequest() {
            setProperties("", "", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> client.testConnection("SomeOrg", null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    class CreateProjectValidation {

        @BeforeEach
        void configured() {
            setProperties("MyOrg", "my-pat", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());
        }

        @Test
        void whenNameSanitizesToBlank_throwsBadRequest() {
            // Toàn ký tự bị cấm -> sau khi làm sạch tên rỗng -> chặn trước khi gọi HTTP.
            assertThatThrownBy(() -> client.createProject("///***", "desc"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenNameNull_throwsBadRequest() {
            assertThatThrownBy(() -> client.createProject(null, "desc"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    class UpdateWorkItemValidation {

        @Test
        void whenNoFieldsToUpdate_throwsBadRequest() {
            setProperties("MyOrg", "my-pat", "7.1");
            when(configRepo.findTopByOrderByConfigIdAsc()).thenReturn(Optional.empty());

            // Cả title lẫn state đều null/blank -> không có gì để patch -> chặn
            // trước khi gọi HTTP (đỡ tốn request rỗng vô nghĩa lên Azure).
            assertThatThrownBy(() -> client.updateWorkItem(1L, "", ""))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }
}
