package com.g105.prms_backend.service;

import java.util.Set;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.dashboard.PmDashboardDto;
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
    private static final Set<String> OPEN_CONFLICT = Set.of("open", "inreview");

    private final ProjectRepository projectRepo;
    private final AssignmentRepository assignmentRepo;
    private final ConflictCaseRepository conflictRepo;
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
                .filter(c -> c.getStatus() != null && OPEN_CONFLICT.contains(c.getStatus().toLowerCase()))
                .count();

        return PmDashboardDto.builder()
                .managedProjectsCount(managedProjects)
                .teamMemberCount(teamMembers)
                .activeAssignmentCount(activeAssignments)
                .openConflictCount(openConflicts)
                .build();
    }
}
