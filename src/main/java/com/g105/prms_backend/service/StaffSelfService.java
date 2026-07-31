package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffSelfService {

    private static final Set<String> OPEN_SKILL_REQ = Set.of("PENDING", "SCHEDULED", "REVIEWED");

    private final AssignmentRepository assignmentRepo;
    private final SkillUpdateRequestRepository skillRequestRepo;
    private final UserAccountRepository userRepo;

    private Integer currentStaffId() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        var account = userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
        return account.getStaff().getStaffId();
    }

    public List<MyAssignmentDto> getMyAssignments() {
        var staffId = currentStaffId();
        return assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .map(a -> MyAssignmentDto.builder()
                .assignmentId(a.getAssignmentId())
                .projectId(a.getProject() != null ? a.getProject().getProjectId() : null)
                .projectCode(a.getProject() != null ? a.getProject().getProjectCode() : null)
                .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                // PM phụ trách dự án + team của chính mình — SCR-24.
                .projectManagerName(a.getProject() != null && a.getProject().getOwnerPm() != null
                        ? a.getProject().getOwnerPm().getFullName() : null)
                .teamName(a.getStaff() != null && a.getStaff().getTeam() != null
                        ? a.getStaff().getTeam().getTeamName() : null)
                .allocationPercent(a.getAllocationPercent())
                .startDate(a.getStartDate())
                .endDate(a.getEndDate())
                .status(a.getStatus())
                .build())
                .collect(Collectors.toList());
    }

    public List<MyAssignmentDto> getMyUpcomingAssignments() {
        LocalDate today = LocalDate.now();
        return getMyAssignments().stream()
                .filter(a -> a.getEndDate() == null || !a.getEndDate().isBefore(today))
                .collect(Collectors.toList());
    }

    /** SCR-23 — Staff dashboard: số liệu thật của chính nhân sự đăng nhập. */
    public StaffDashboardDto getDashboard() {
        Integer staffId = currentStaffId();
        LocalDate today = LocalDate.now();

        long activeProjects = assignmentRepo.findActiveByStaff(staffId).stream()
                .filter(a -> a.getProject() != null)
                .map(a -> a.getProject().getProjectId())
                .distinct()
                .count();

        BigDecimal totalAlloc = assignmentRepo.sumAllocationByStaff(staffId);
        int totalAllocationPercent = totalAlloc != null ? totalAlloc.intValue() : 0;

        long upcoming = assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .filter(a -> a.getStartDate() != null && a.getStartDate().isAfter(today))
                .count();

        long openSkillRequests = skillRequestRepo.findByStaff(staffId).stream()
                .filter(r -> r.getStatus() != null && OPEN_SKILL_REQ.contains(r.getStatus().toUpperCase()))
                .count();

        return StaffDashboardDto.builder()
                .activeProjectCount(activeProjects)
                .totalAllocationPercent(totalAllocationPercent)
                .upcomingAssignmentCount(upcoming)
                .openSkillRequestCount(openSkillRequests)
                .build();
    }
}
