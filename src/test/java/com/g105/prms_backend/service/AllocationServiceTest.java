package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.allocation.AllocationDto;
import com.g105.prms_backend.model.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link AllocationService} — service chỉ ĐỌC (không tạo/sửa/xoá
 * allocation, việc đó thuộc {@code AllocationRequestService}), phục vụ màn hình
 * RM xem workload toàn tổ chức.
 */
@ExtendWith(MockitoExtension.class)
class AllocationServiceTest {

    @Mock private AssignmentRepository assignmentRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private ProjectRepository projectRepo;

    private AllocationService service;

    @BeforeEach
    void setUp() {
        service = new AllocationService(assignmentRepo, staffRepo, projectRepo);
    }

    private Project project(Long id, String name) {
        return Project.builder().projectId(id).projectName(name).build();
    }

    private StaffMember staff(int id, String name) {
        return StaffMember.builder().staffId(id).fullName(name).build();
    }

    @Nested
    class GetAllocations {

        @Test
        void getAllocations_excludesDeletedAssignments() {
            Assignment deleted = Assignment.builder()
                .assignmentId(1L).deleted(true)
                .staff(staff(1, "A")).project(project(10L, "P1"))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(deleted));

            List<AllocationDto> result = service.getAllocations(null, null);

            assertThat(result).isEmpty();
        }

        @Test
        void getAllocations_filtersByProjectId() {
            Assignment inProject = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "Nguyen A")).project(project(10L, "P1"))
                .build();
            Assignment otherProject = Assignment.builder()
                .assignmentId(2L).deleted(false)
                .staff(staff(2, "Tran B")).project(project(20L, "P2"))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(inProject, otherProject));

            List<AllocationDto> result = service.getAllocations(10L, null);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getProjectId()).isEqualTo(10L);
        }

        @Test
        void getAllocations_searchMatchesStaffNameCaseInsensitive() {
            Assignment a = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "Nguyen Van Anh")).project(project(10L, "P1"))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(a));

            List<AllocationDto> result = service.getAllocations(null, "VAN ANH");

            assertThat(result).hasSize(1);
        }

        @Test
        void getAllocations_searchMatchesProjectNameAndExcludesNonMatching() {
            Assignment match = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "A")).project(project(10L, "Dự án Alpha"))
                .build();
            Assignment noMatch = Assignment.builder()
                .assignmentId(2L).deleted(false)
                .staff(staff(2, "B")).project(project(20L, "Dự án Beta"))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(match, noMatch));

            List<AllocationDto> result = service.getAllocations(null, "alpha");

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getProjectName()).isEqualTo("Dự án Alpha");
        }

        @Test
        void getAllocations_statusUpcoming_whenStartDateAfterToday() {
            Assignment a = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "A")).project(project(10L, "P1"))
                .startDate(LocalDate.now().plusDays(5))
                .endDate(LocalDate.now().plusDays(30))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(a));

            List<AllocationDto> result = service.getAllocations(null, null);

            assertThat(result.get(0).getStatus()).isEqualTo("UPCOMING");
        }

        @Test
        void getAllocations_statusEnded_whenEndDateBeforeToday() {
            Assignment a = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "A")).project(project(10L, "P1"))
                .startDate(LocalDate.now().minusDays(30))
                .endDate(LocalDate.now().minusDays(1))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(a));

            List<AllocationDto> result = service.getAllocations(null, null);

            assertThat(result.get(0).getStatus()).isEqualTo("ENDED");
        }

        @Test
        void getAllocations_statusActive_whenTodayWithinRange() {
            Assignment a = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "A")).project(project(10L, "P1"))
                .startDate(LocalDate.now().minusDays(5))
                .endDate(LocalDate.now().plusDays(5))
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(a));

            List<AllocationDto> result = service.getAllocations(null, null);

            assertThat(result.get(0).getStatus()).isEqualTo("ACTIVE");
        }

        @Test
        void getAllocations_allocationPercentDefaultsToZeroWhenNull() {
            Assignment a = Assignment.builder()
                .assignmentId(1L).deleted(false)
                .staff(staff(1, "A")).project(project(10L, "P1"))
                .allocationPercent(null)
                .build();
            when(assignmentRepo.findAll()).thenReturn(List.of(a));

            List<AllocationDto> result = service.getAllocations(null, null);

            assertThat(result.get(0).getAllocationPercent()).isZero();
        }
    }

    @Nested
    class GetTimeline {

        @Test
        void getTimeline_buildsOneEntryPerStaffWithBars() {
            StaffMember s = staff(1, "Nguyen A");
            when(staffRepo.findAll()).thenReturn(List.of(s));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("75"));

            Assignment bar = Assignment.builder()
                .assignmentId(1L).project(project(10L, "P1"))
                .allocationPercent(new BigDecimal("75"))
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 6, 30))
                .build();
            when(assignmentRepo.findActiveByStaff(1)).thenReturn(List.of(bar));

            List<AllocationTimelineDto> result = service.getTimeline(null, null);

            assertThat(result).hasSize(1);
            AllocationTimelineDto dto = result.get(0);
            assertThat(dto.getStaffId()).isEqualTo(1);
            assertThat(dto.getTotalUtilization()).isEqualTo(75);
            assertThat(dto.getAssignments()).hasSize(1);
            assertThat(dto.getAssignments().get(0).getProjectName()).isEqualTo("P1");
        }

        @Test
        void getTimeline_whenSumAllocationNull_defaultsToZero() {
            StaffMember s = staff(2, "Tran B");
            when(staffRepo.findAll()).thenReturn(List.of(s));
            when(assignmentRepo.sumAllocationByStaff(2)).thenReturn(null);
            when(assignmentRepo.findActiveByStaff(2)).thenReturn(Collections.emptyList());

            List<AllocationTimelineDto> result = service.getTimeline(null, null);

            assertThat(result.get(0).getTotalUtilization()).isZero();
        }

        @Test
        void getTimeline_whenNoStaff_returnsEmptyList() {
            when(staffRepo.findAll()).thenReturn(Collections.emptyList());

            List<AllocationTimelineDto> result = service.getTimeline(null, null);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class GetProjectLookup {

        @Test
        void getProjectLookup_mapsIdAndNameOnly() {
            when(projectRepo.findAll()).thenReturn(List.of(project(10L, "Dự án Alpha")));

            List<ProjectLookupDto> result = service.getProjectLookup();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(10L);
            assertThat(result.get(0).getName()).isEqualTo("Dự án Alpha");
        }

        @Test
        void getProjectLookup_whenNoProjects_returnsEmptyList() {
            when(projectRepo.findAll()).thenReturn(Collections.emptyList());

            List<ProjectLookupDto> result = service.getProjectLookup();

            assertThat(result).isEmpty();
        }
    }
}
