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

@Service
@RequiredArgsConstructor
public class DirectorDashboardService {

    private final ProjectRepository projectRepo;
    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final EscalationCaseRepository escalationRepo;
    private final ReportService reportService;
    private final ResourceRequirementService hiringService;
    private final EffortCalculationService effortCalc;

    public DirectorDashboardDto getDashboard() {
        long projectsCount = projectRepo.count();

        var staffList = staffRepo.findAllActiveWithTeam();
        long resourcesCount = staffList.size();

        // LƯU Ý: đây là TỈ LỆ ĐẦU NGƯỜI đang có việc, không phải mức effort trung bình.
        // Giữ nguyên ý nghĩa cũ để không phá số liệu Giám đốc đang quen đọc; chỉ đổi
        // cách xác định "đang có việc" từ tổng phần trăm phân bổ (không lọc theo thời
        // gian) sang đỉnh tải theo ngày trong cửa sổ sắp tới.
        int avgUtilization = 0;
        if (!staffList.isEmpty()) {
            java.time.LocalDate today = java.time.LocalDate.now();
            var peaks = effortCalc.peakUtilizationOf(
                    staffList.stream().map(s -> s.getStaffId()).collect(Collectors.toList()),
                    today, today.plusDays(EffortCalculationService.DEFAULT_HORIZON_DAYS));
            long busyCount = peaks.values().stream().filter(p -> p != null && p.signum() > 0).count();
            avgUtilization = (int) Math.round((busyCount * 100.0) / staffList.size());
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
