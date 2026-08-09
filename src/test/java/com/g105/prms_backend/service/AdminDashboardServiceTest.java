package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import com.g105.prms_backend.model.dto.admin.AdminDashboardStatsDto;
import com.g105.prms_backend.model.dto.admin.AuditLogDto;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ProjectTypeRepository;
import com.g105.prms_backend.repository.ReportTypeRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link AdminDashboardService}.
 */
@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock private UserAccountRepository userRepo;
    @Mock private ProjectTypeRepository projectTypeRepo;
    @Mock private ReportTypeRepository reportTypeRepo;
    @Mock private AuditLogRepository auditLogRepo;

    private AdminDashboardService service;

    @BeforeEach
    void setUp() {
        service = new AdminDashboardService(userRepo, projectTypeRepo, reportTypeRepo, auditLogRepo);
    }

    @Nested
    class GetStats {

        @Test
        void aggregatesAllFourCounts() {
            when(userRepo.count()).thenReturn(50L);
            when(projectTypeRepo.countByActiveTrue()).thenReturn(5L);
            when(reportTypeRepo.countByActiveTrue()).thenReturn(3L);
            when(auditLogRepo.countToday(any(), any())).thenReturn(12L);

            AdminDashboardStatsDto dto = service.getStats();

            assertThat(dto.getTotalUsers()).isEqualTo(50);
            assertThat(dto.getTotalProjectTypes()).isEqualTo(5);
            assertThat(dto.getTotalReportTypes()).isEqualTo(3);
            assertThat(dto.getTodayLogsCount()).isEqualTo(12);
        }
    }

    @Nested
    class GetRecentAuditLogs {

        @Test
        void whenActorAccountNull_actorUserIdIsNull() {
            AuditLog log = AuditLog.builder().auditId(1L).actorAccount(null)
                .entityType("Project").action("CREATE").build();
            Page<AuditLog> page = new PageImpl<>(List.of(log));
            when(auditLogRepo.findAllByOrderByTimestampDesc(org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(page);

            List<AuditLogDto> result = service.getRecentAuditLogs(0, 10);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getActorUserId()).isNull();
        }

        @Test
        void mapsActorUserIdWhenPresent() {
            UserAccount actor = UserAccount.builder().userId(1).build();
            AuditLog log = AuditLog.builder().auditId(1L).actorAccount(actor)
                .entityType("Project").action("UPDATE").build();
            Page<AuditLog> page = new PageImpl<>(List.of(log));
            when(auditLogRepo.findAllByOrderByTimestampDesc(org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(page);

            List<AuditLogDto> result = service.getRecentAuditLogs(0, 10);

            assertThat(result.get(0).getActorUserId()).isEqualTo(1);
        }

        @Test
        void whenNoLogs_returnsEmptyList() {
            when(auditLogRepo.findAllByOrderByTimestampDesc(org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.emptyList()));

            List<AuditLogDto> result = service.getRecentAuditLogs(0, 10);

            assertThat(result).isEmpty();
        }
    }
}
