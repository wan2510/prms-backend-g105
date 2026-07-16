package com.g105.prms_backend.service;

import com.g105.prms_backend.model.dto.admin.AdminDashboardStatsDto;
import com.g105.prms_backend.model.dto.admin.AuditLogDto;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class AdminDashboardService {

    private final UserAccountRepository userRepo;
    private final ProjectTypeRepository projectTypeRepo;
    private final ReportTypeRepository reportTypeRepo;
    private final AuditLogRepository auditLogRepo;

    public AdminDashboardStatsDto getStats() {
        LocalDate today = LocalDate.now();
        OffsetDateTime startOfDay = today.atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime endOfDay   = today.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);

        return AdminDashboardStatsDto.builder()
            .totalUsers(userRepo.count())
            .totalProjectTypes(projectTypeRepo.countByActiveTrue())
            .totalReportTypes(reportTypeRepo.countByActiveTrue())
            .todayLogsCount(auditLogRepo.countToday(startOfDay, endOfDay))
            .build();
    }

    public List<AuditLogDto> getRecentAuditLogs(int page, int size) {
        return auditLogRepo.findAllByOrderByTimestampDesc(PageRequest.of(page, size))
            .stream().map(this::toDto).collect(Collectors.toList());
    }

    private AuditLogDto toDto(AuditLog a) {
        return AuditLogDto.builder()
            .auditId(a.getAuditId())
            .actorUserId(a.getActorAccount() != null ? a.getActorAccount().getUserId() : null)
            .entityType(a.getEntityType())
            .entityId(a.getEntityId())
            .action(a.getAction())
            .oldValue(a.getOldValue())
            .newValue(a.getNewValue())
            .ipAddress(a.getIpAddress())
            .timestamp(a.getTimestamp())
            .build();
    }
}
