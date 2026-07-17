package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.dashboard.DirectorDashboardDto;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * BF-09 "Periodic Resource Reporting" cấp Director — tổng hợp centre-wide,
 * KHÔNG dùng lại /api/conflicts/dashboard/* (những endpoint đó scoped theo
 * RM, xem ghi chú trong ConflictService/ConflictController).
 */
@Service
@RequiredArgsConstructor
public class DirectorDashboardService {

    private final ProjectRepository projectRepo;
    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final EscalationCaseRepository escalationRepo;
    private final ReportService reportService;
    private final ResourceRequirementService hiringService;

    public DirectorDashboardDto getDashboard() {
        long projectsCount = projectRepo.count();

        var staffList = staffRepo.findAllActiveWithTeam();
        long resourcesCount = staffList.size();

        int avgUtilization = 0;
        if (!staffList.isEmpty()) {
            long allocatedCount = staffList.stream()
                .filter(s -> {
                    BigDecimal alloc = assignmentRepo.sumAllocationByStaff(s.getStaffId());
                    return alloc != null && alloc.compareTo(BigDecimal.ZERO) > 0;
                })
                .count();
            avgUtilization = (int) Math.round((allocatedCount * 100.0) / staffList.size());
        }

        long escalationsCount = escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING").size();

        List<com.g105.prms_backend.model.dto.report.ReportDto> recentReports =
            reportService.list(null, null, null).stream().limit(5).collect(Collectors.toList());

        List<com.g105.prms_backend.model.dto.requirement.HiringRequestDto> pendingHiring =
            hiringService.listDto().stream()
                .filter(h -> "PENDING".equalsIgnoreCase(h.getStatus()))
                .collect(Collectors.toList());

        return DirectorDashboardDto.builder()
            .projectsCount(projectsCount)
            .resourcesCount(resourcesCount)
            .avgUtilization(avgUtilization)
            .escalationsCount(escalationsCount)
            .recentReports(recentReports)
            .pendingHiringRequests(pendingHiring)
            .build();
    }
}
