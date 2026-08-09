package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.dashboard.PmDashboardDto;
import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;

/**
 * Unit test cho {@link PmDashboardService}. Trọng tâm: "conflict mở" = mọi
 * trạng thái khác CLOSED (không phải danh sách trạng thái cụ thể — comment
 * trong code ghi rõ đây là bug cũ đã sửa, trước đây so sánh nhầm với
 * "open"/"inreview" khiến bộ đếm luôn = 0).
 */
@ExtendWith(MockitoExtension.class)
class PmDashboardServiceTest {

    @Mock private ProjectRepository projectRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private ConflictCaseRepository conflictRepo;
    @Mock private AllocationRequestRepository allocationRequestRepo;
    @Mock private CurrentUserService currentUser;

    private PmDashboardService service;
    private static final Integer PM_ID = 1;

    @BeforeEach
    void setUp() {
        service = new PmDashboardService(projectRepo, assignmentRepo, conflictRepo, allocationRequestRepo, currentUser);
        when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(PM_ID).build());
    }

    private StaffMember pm() {
        return StaffMember.builder().staffId(PM_ID).build();
    }

    @Nested
    class GetDashboard {

        @Test
        void countsOnlyOwnManagedProjects() {
            Project mine = Project.builder().projectId(1L).ownerPm(pm()).build();
            Project others = Project.builder().projectId(2L).ownerPm(StaffMember.builder().staffId(999).build()).build();
            when(projectRepo.findAll()).thenReturn(List.of(mine, others));
            when(assignmentRepo.findAll()).thenReturn(Collections.emptyList());
            when(conflictRepo.findByPmStaffId(PM_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_ID))
                .thenReturn(Collections.emptyList());

            PmDashboardDto dto = service.getDashboard();

            assertThat(dto.getManagedProjectsCount()).isEqualTo(1);
        }

        @Test
        void countsDistinctTeamMembersAcrossAssignments() {
            Project mine = Project.builder().projectId(1L).ownerPm(pm()).build();
            when(projectRepo.findAll()).thenReturn(List.of(mine));
            StaffMember s1 = StaffMember.builder().staffId(10).build();
            Assignment a1 = Assignment.builder().assignmentId(1L).project(mine).staff(s1).status("active").deleted(false).build();
            Assignment a2 = Assignment.builder().assignmentId(2L).project(mine).staff(s1).status("active").deleted(false).build(); // cùng staff
            when(assignmentRepo.findAll()).thenReturn(List.of(a1, a2));
            when(conflictRepo.findByPmStaffId(PM_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_ID))
                .thenReturn(Collections.emptyList());

            PmDashboardDto dto = service.getDashboard();

            assertThat(dto.getTeamMemberCount()).isEqualTo(1);
            assertThat(dto.getActiveAssignmentCount()).isEqualTo(2);
        }

        @Test
        void excludesDeletedAssignmentsAndOtherPmProjects() {
            Project mine = Project.builder().projectId(1L).ownerPm(pm()).build();
            Project others = Project.builder().projectId(2L).ownerPm(StaffMember.builder().staffId(999).build()).build();
            when(projectRepo.findAll()).thenReturn(List.of(mine));
            Assignment deleted = Assignment.builder().assignmentId(1L).project(mine)
                .staff(StaffMember.builder().staffId(10).build()).status("active").deleted(true).build();
            Assignment otherPm = Assignment.builder().assignmentId(2L).project(others)
                .staff(StaffMember.builder().staffId(11).build()).status("active").deleted(false).build();
            when(assignmentRepo.findAll()).thenReturn(List.of(deleted, otherPm));
            when(conflictRepo.findByPmStaffId(PM_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_ID))
                .thenReturn(Collections.emptyList());

            PmDashboardDto dto = service.getDashboard();

            assertThat(dto.getActiveAssignmentCount()).isZero();
            assertThat(dto.getTeamMemberCount()).isZero();
        }

        @Test
        void openConflict_excludesOnlyClosedStatus() {
            when(projectRepo.findAll()).thenReturn(Collections.emptyList());
            when(assignmentRepo.findAll()).thenReturn(Collections.emptyList());
            ConflictCase detected = ConflictCase.builder().conflictCaseId(1L).status("DETECTED").build();
            ConflictCase closed = ConflictCase.builder().conflictCaseId(2L).status("CLOSED").build();
            ConflictCase raising = ConflictCase.builder().conflictCaseId(3L).status("RAISING").build();
            when(conflictRepo.findByPmStaffId(PM_ID)).thenReturn(List.of(detected, closed, raising));
            when(allocationRequestRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_ID))
                .thenReturn(Collections.emptyList());

            PmDashboardDto dto = service.getDashboard();

            assertThat(dto.getOpenConflictCount()).isEqualTo(2); // chỉ loại CLOSED
        }

        @Test
        void pendingApproval_countsOnlyReviewedStatus() {
            when(projectRepo.findAll()).thenReturn(Collections.emptyList());
            when(assignmentRepo.findAll()).thenReturn(Collections.emptyList());
            when(conflictRepo.findByPmStaffId(PM_ID)).thenReturn(Collections.emptyList());
            AllocationRequest reviewed = AllocationRequest.builder().id(1L).status("REVIEWED").build();
            AllocationRequest submitted = AllocationRequest.builder().id(2L).status("SUBMITTED").build();
            when(allocationRequestRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_ID))
                .thenReturn(List.of(reviewed, submitted));

            PmDashboardDto dto = service.getDashboard();

            assertThat(dto.getPendingApprovalCount()).isEqualTo(1);
        }
    }
}
