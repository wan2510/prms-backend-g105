package com.g105.prms_backend.service;

import java.util.Set;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.dashboard.PmDashboardDto;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;

import lombok.RequiredArgsConstructor;

/**
 * SCR-23 — Project Manager dashboard. Số liệu tính live từ Project/Assignment/
 * ConflictCase, KHÔNG hardcode.
 */
@Service
@RequiredArgsConstructor
public class PmDashboardService {

    private static final Set<String> ACTIVE_ASSIGNMENT = Set.of("active", "confirmed");
    /**
     * Conflict "đang mở" = mọi trạng thái CHƯA đóng. Từ vựng thật của
     * chk_conflict_status: DETECTED | ANALYSING | RESOLVING | RAISING | DECIDED |
     * UPDATED | CLOSED — nên chỉ cần loại CLOSED (trước đây so với "open"/"inreview"
     * nên bộ đếm luôn bằng 0).
     */
    private static final Set<String> CLOSED_CONFLICT = Set.of("closed");

    private final ProjectRepository projectRepo;
    private final AssignmentRepository assignmentRepo;
    private final ConflictCaseRepository conflictRepo;
    private final AllocationRequestRepository allocationRequestRepo;
    private final CurrentUserService currentUser;

    public PmDashboardDto getDashboard() {
        Integer me = currentUser.getStaff().getStaffId();

        long managedProjects = projectRepo.findAll().stream()
                .filter(p -> p.getOwnerPm() != null && me.equals(p.getOwnerPm().getStaffId()))
                .count();

        var myAssignments = assignmentRepo.findAll().stream()
                .filter(a -> !a.isDeleted()
                        && a.getProject() != null
                        && a.getProject().getOwnerPm() != null
                        && me.equals(a.getProject().getOwnerPm().getStaffId()))
                .toList();

        long activeAssignments = myAssignments.stream()
                .filter(a -> a.getStatus() != null && ACTIVE_ASSIGNMENT.contains(a.getStatus().toLowerCase()))
                .count();

        long teamMembers = myAssignments.stream()
                .filter(a -> a.getStaff() != null)
                .map(a -> a.getStaff().getStaffId())
                .distinct()
                .count();

        long openConflicts = conflictRepo.findByPmStaffId(me).stream()
                .filter(c -> c.getStatus() == null || !CLOSED_CONFLICT.contains(c.getStatus().toLowerCase()))
                .count();

        // Yêu cầu nguồn lực TL đã gửi ứng viên, đang chờ chính PM này duyệt (SCR-47).
        // Dùng làm badge "cần xử lý" trên dashboard/menu — thay cho realtime notification.
        long pendingApproval = allocationRequestRepo
                .findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me).stream()
                .filter(r -> "REVIEWED".equalsIgnoreCase(r.getStatus()))
                .count();

        return PmDashboardDto.builder()
                .managedProjectsCount(managedProjects)
                .teamMemberCount(teamMembers)
                .activeAssignmentCount(activeAssignments)
                .openConflictCount(openConflicts)
                .pendingApprovalCount(pendingApproval)
                .build();
    }
}
