package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.UserAccount;

/**
 * Repository test cho {@link AuditLogRepository}. Setup ở
 * {@link AbstractRepositoryTest}. Bảng {@code audit_log} chỉ ghi thêm, không
 * xoá mềm, khá đơn giản so với các repository trước.
 */
class AuditLogRepositoryTest extends AbstractRepositoryTest {

    @Autowired private AuditLogRepository repo;

    private AuditLog.AuditLogBuilder baseLog() {
        return AuditLog.builder()
            .entityType("Project").entityId("1").action("CREATE").timestamp(OffsetDateTime.now());
    }

    @Nested
    class FindAllByOrderByTimestampDesc {

        @Test
        void ordersNewestFirst() {
            em.persistAndFlush(baseLog().timestamp(OffsetDateTime.now().minusDays(2)).build());
            em.persistAndFlush(baseLog().timestamp(OffsetDateTime.now()).build());
            em.clear();

            Page<AuditLog> result = repo.findAllByOrderByTimestampDesc(PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getTimestamp())
                .isAfter(result.getContent().get(1).getTimestamp());
        }

        @Test
        void whenActorPresent_mappedCorrectly() {
            Role role = em.persistFlushFind(Role.builder().code("ADMIN" + System.nanoTime()).name("Admin").active(true).build());
            UserAccount actor = em.persistFlushFind(UserAccount.builder()
                .username("admin" + System.nanoTime()).email("admin" + System.nanoTime() + "@x.com")
                .role(role).status("ACTIVE").failedLoginCount(0).deleted(false).build());
            em.persistAndFlush(baseLog().actorAccount(actor).build());
            em.clear();

            Page<AuditLog> result = repo.findAllByOrderByTimestampDesc(PageRequest.of(0, 10));

            assertThat(result.getContent().get(0).getActorAccount().getUserId()).isEqualTo(actor.getUserId());
        }

        @Test
        void respectsPageSize() {
            for (int i = 0; i < 5; i++) {
                em.persistAndFlush(baseLog().build());
            }
            em.clear();

            Page<AuditLog> result = repo.findAllByOrderByTimestampDesc(PageRequest.of(0, 3));

            assertThat(result.getContent()).hasSize(3);
            assertThat(result.getTotalElements()).isEqualTo(5);
        }
    }

    @Nested
    class CountToday {

        @Test
        void countsOnlyWithinHalfOpenRange() {
            OffsetDateTime startOfDay = OffsetDateTime.now().withHour(0).withMinute(0).withSecond(0).withNano(0);
            OffsetDateTime endOfDay = startOfDay.plusDays(1);

            em.persistAndFlush(baseLog().timestamp(startOfDay.plusHours(10)).build()); // trong ngày
            em.persistAndFlush(baseLog().timestamp(startOfDay).build()); // đúng mốc đầu -> tính
            em.persistAndFlush(baseLog().timestamp(endOfDay).build()); // đúng mốc cuối -> KHÔNG tính (nửa mở)
            em.persistAndFlush(baseLog().timestamp(startOfDay.minusSeconds(1)).build()); // trước ngày -> không tính
            em.clear();

            long count = repo.countToday(startOfDay, endOfDay);

            assertThat(count).isEqualTo(2);
        }

        @Test
        void whenNoLogsInRange_returnsZero() {
            OffsetDateTime start = OffsetDateTime.now().plusDays(10);
            OffsetDateTime end = start.plusDays(1);

            long count = repo.countToday(start, end);

            assertThat(count).isZero();
        }
    }
}
