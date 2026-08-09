package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;

/**
 * Unit test cho {@link AuditService} — được mock ở mọi service khác trong hệ
 * thống, nhưng bản thân nó có logic đáng test trực tiếp: chuẩn hoá action về
 * đúng bộ từ vựng {@code chk_audit_action} (tránh SQL Error 547 đã từng xảy
 * ra thật, ghi rõ trong Javadoc gốc), và bọc giá trị thành JSON hợp lệ cho
 * {@code ISJSON()} (SQL Server không chấp nhận scalar JSON).
 */
@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock private AuditLogRepository auditLogRepo;

    private AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(auditLogRepo);
        when(auditLogRepo.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private AuditLog captureSavedLog() {
        var captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepo).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    class ActionNormalization {

        @Test
        void whenActionNull_defaultsToUpdate() {
            service.log(null, "Project", 1L, null, null, null);

            assertThat(captureSavedLog().getAction()).isEqualTo("UPDATE");
        }

        @Test
        void whenActionBlank_defaultsToUpdate() {
            service.log(null, "Project", 1L, "   ", null, null);

            assertThat(captureSavedLog().getAction()).isEqualTo("UPDATE");
        }

        @Test
        void whenActionAlreadyValid_keptAsIs() {
            service.log(null, "Project", 1L, "create", null, null); // chữ thường

            assertThat(captureSavedLog().getAction()).isEqualTo("CREATE");
        }

        @Test
        void whenActionIsKnownAlias_mapsToAllowedValue() {
            service.log(null, "LeaveRequest", 1L, "CANCEL", null, null);

            assertThat(captureSavedLog().getAction()).isEqualTo("UPDATE");
        }

        @Test
        void whenActionIsRaiseConflictAlias_mapsToEscalate() {
            service.log(null, "AllocationRequest", 1L, "RAISE_CONFLICT", null, null);

            assertThat(captureSavedLog().getAction()).isEqualTo("ESCALATE");
        }

        @Test
        void whenActionIsCompletelyUnknown_defaultsToUpdate() {
            service.log(null, "X", 1L, "SOME_RANDOM_ACTION", null, null);

            assertThat(captureSavedLog().getAction()).isEqualTo("UPDATE");
        }

        @Test
        void whenAliasApplied_preservesOriginalActionNameInNewValue() {
            service.log(null, "LeaveRequest", 1L, "CANCEL", null, "{\"status\":\"CANCELLED\"}");

            AuditLog saved = captureSavedLog();
            assertThat(saved.getAction()).isEqualTo("UPDATE"); // action cột chuẩn hoá
            assertThat(saved.getNewValue())
                .contains("\"action\":\"CANCEL\"") // nhưng tên gốc vẫn còn trong new_value
                .contains("\"data\""); // kèm data gốc
        }

        @Test
        void whenNoAliasApplied_newValueNotWrapped() {
            service.log(null, "Project", 1L, "CREATE", null, "{\"status\":\"ACTIVE\"}");

            AuditLog saved = captureSavedLog();
            // Không bị bọc thêm {"action":...,"data":...} vì CREATE đã hợp lệ sẵn.
            assertThat(saved.getNewValue()).doesNotContain("\"action\":\"CREATE\"");
        }
    }

    @Nested
    class JsonNormalization {

        @Test
        void whenValueNull_staysNull() {
            service.log(null, "Project", 1L, "CREATE", null, null);

            assertThat(captureSavedLog().getOldValue()).isNull();
            assertThat(captureSavedLog().getNewValue()).isNull();
        }

        @Test
        void whenValueBlank_becomesNull() {
            service.log(null, "Project", 1L, "CREATE", "   ", null);

            assertThat(captureSavedLog().getOldValue()).isNull();
        }

        @Test
        void whenPlainStringGiven_wrapsIntoJsonObject() {
            // Đây chính là bug cũ đã gây SQL Error 547 (chuỗi thô "SUBMITTED" không
            // phải JSON hợp lệ theo ISJSON()) — giờ phải luôn được bọc lại.
            service.log(null, "AllocationRequest", 1L, "UPDATE", null, "SUBMITTED");

            assertThat(captureSavedLog().getNewValue()).isEqualTo("{\"value\":\"SUBMITTED\"}");
        }

        @Test
        void whenAlreadyValidJsonObject_keptUnchanged() {
            String json = "{\"status\":\"ACTIVE\",\"count\":5}";
            service.log(null, "Project", 1L, "UPDATE", null, json);

            assertThat(captureSavedLog().getNewValue()).isEqualTo(json);
        }

        @Test
        void whenAlreadyValidJsonArray_keptUnchanged() {
            String json = "[1,2,3]";
            service.log(null, "Project", 1L, "UPDATE", null, json);

            assertThat(captureSavedLog().getNewValue()).isEqualTo(json);
        }

        @Test
        void whenLooksLikeJsonButMalformed_fallsBackToWrapping() {
            // Bắt đầu bằng '{' nhưng cú pháp sai -> không parse được -> bọc lại như chuỗi thường.
            String malformed = "{not valid json";
            service.log(null, "Project", 1L, "UPDATE", null, malformed);

            assertThat(captureSavedLog().getNewValue()).isEqualTo("{\"value\":\"" + malformed + "\"}");
        }

        @Test
        void whenScalarJsonValue_stillWrapped() {
            // ISJSON() của SQL Server không chấp nhận scalar (số/chuỗi/boolean trần) dù
            // "123" hay "true" là JSON hợp lệ về mặt cú pháp -> vẫn phải bọc thành object.
            service.log(null, "Project", 1L, "UPDATE", null, "123");

            assertThat(captureSavedLog().getNewValue()).isEqualTo("{\"value\":\"123\"}");
        }
    }

    @Nested
    class EntityIdHandling {

        @Test
        void whenEntityIdNull_storesZero() {
            service.log(null, "Project", null, "CREATE", null, null);

            assertThat(captureSavedLog().getEntityId()).isEqualTo("0");
        }

        @Test
        void whenEntityIdLong_convertsToString() {
            service.log(null, "Project", 100L, "CREATE", null, null);

            assertThat(captureSavedLog().getEntityId()).isEqualTo("100");
        }

        @Test
        void whenEntityIdInteger_convertsToString() {
            service.log(null, "StaffMember", 5, "CREATE", null, null);

            assertThat(captureSavedLog().getEntityId()).isEqualTo("5");
        }
    }

    @Nested
    class ActorAndFullPayload {

        @Test
        void storesActorAccountReference() {
            UserAccount actor = UserAccount.builder().userId(1).username("admin1").build();
            service.log(actor, "Project", 1L, "CREATE", null, null);

            assertThat(captureSavedLog().getActorAccount()).isEqualTo(actor);
        }

        @Test
        void whenActorNull_storesNullActorWithoutError() {
            service.log(null, "Project", 1L, "CREATE", null, null);

            assertThat(captureSavedLog().getActorAccount()).isNull();
        }

        @Test
        void storesEntityTypeAsGiven() {
            service.log(null, "SkillUpdateRequest", 1L, "CREATE", null, null);

            assertThat(captureSavedLog().getEntityType()).isEqualTo("SkillUpdateRequest");
        }
    }
}
