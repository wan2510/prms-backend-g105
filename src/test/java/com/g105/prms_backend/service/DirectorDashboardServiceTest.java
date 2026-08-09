package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.dashboard.DirectorDashboardDto;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link DirectorDashboardService}. LƯU Ý QUAN TRỌNG:
 * {@code avgUtilization} thực chất là "% nhân sự có ÍT NHẤT 1 allocation > 0",
 * KHÔNG PHẢI "trung bình % phân bổ" như tên field gợi ý — dễ hiểu nhầm khi
 * đọc code, test đặt tên rõ để tránh hiểu sai lần sau.
 */
@ExtendWith(MockitoExtension.class)
class DirectorDashboardServiceTest {

    @Mock private ProjectRepository projectRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private EscalationCaseRepository escalationRepo;
    @Mock private ReportService reportService;
    @Mock private ResourceRequirementService hiringService;

    private DirectorDashboardService service;

    @BeforeEach
    void setUp() {
        service = new DirectorDashboardService(
            projectRepo, staffRepo, assignmentRepo, escalationRepo, reportService, hiringService);
    }

    @Nested
    class GetDashboard {

        @Test
        void whenNoStaff_utilizationIsZeroWithoutDivideByZero() {
            when(projectRepo.count()).thenReturn(0L);
            when(staffRepo.findAllActiveWithTeam()).thenReturn(Collections.emptyList());
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(Collections.emptyList());
            when(reportService.list(null, null, null)).thenReturn(Collections.emptyList());
            when(hiringService.listDto()).thenReturn(Collections.emptyList());

            DirectorDashboardDto dto = service.getDashboard();

            assertThat(dto.getAvgUtilization()).isZero();
        }

        @Test
        void utilizationField_isPercentOfStaffWithAnyAllocationNotTrueAverage() {
            StaffMember s1 = StaffMember.builder().staffId(1).build();
            StaffMember s2 = StaffMember.builder().staffId(2).build();
            when(projectRepo.count()).thenReturn(0L);
            when(staffRepo.findAllActiveWithTeam()).thenReturn(List.of(s1, s2));
            when(assignmentRepo.sumAllocationByStaff(1)).thenReturn(new BigDecimal("100")); // full
            when(assignmentRepo.sumAllocationByStaff(2)).thenReturn(new BigDecimal("1"));   // chỉ cần > 0
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(Collections.emptyList());
            when(reportService.list(null, null, null)).thenReturn(Collections.emptyList());
            when(hiringService.listDto()).thenReturn(Collections.emptyList());

            DirectorDashboardDto dto = service.getDashboard();

            // Cả 2 đều tính là "có phân bổ" dù 1 người chỉ 1% -> 100%, KHÔNG PHẢI (100+1)/2=50.5%.
            assertThat(dto.getAvgUtilization()).isEqualTo(100);
        }

        @Test
        void recentReports_limitedToFive() {
            when(projectRepo.count()).thenReturn(0L);
            when(staffRepo.findAllActiveWithTeam()).thenReturn(Collections.emptyList());
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(Collections.emptyList());
            List<ReportDto> sevenReports = new java.util.ArrayList<>();
            for (int i = 1; i <= 7; i++) sevenReports.add(ReportDto.builder().reportId((long) i).build());
            when(reportService.list(null, null, null)).thenReturn(sevenReports);
            when(hiringService.listDto()).thenReturn(Collections.emptyList());

            DirectorDashboardDto dto = service.getDashboard();

            assertThat(dto.getRecentReports()).hasSize(5);
        }

        @Test
        void pendingHiring_filtersOnlyPendingStatus() {
            when(projectRepo.count()).thenReturn(0L);
            when(staffRepo.findAllActiveWithTeam()).thenReturn(Collections.emptyList());
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(Collections.emptyList());
            when(reportService.list(null, null, null)).thenReturn(Collections.emptyList());
            HiringRequestDto pending = HiringRequestDto.builder().id(1L).status("PENDING").build();
            HiringRequestDto approved = HiringRequestDto.builder().id(2L).status("APPROVED").build();
            when(hiringService.listDto()).thenReturn(List.of(pending, approved));

            DirectorDashboardDto dto = service.getDashboard();

            assertThat(dto.getPendingHiringRequests()).hasSize(1);
        }

        @Test
        void escalationsCount_onlyPendingStatus() {
            when(projectRepo.count()).thenReturn(0L);
            when(staffRepo.findAllActiveWithTeam()).thenReturn(Collections.emptyList());
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(
                List.of(EscalationCase.builder().escalationCaseId(1L).status("PENDING").build()));
            when(reportService.list(null, null, null)).thenReturn(Collections.emptyList());
            when(hiringService.listDto()).thenReturn(Collections.emptyList());

            DirectorDashboardDto dto = service.getDashboard();

            assertThat(dto.getEscalationsCount()).isEqualTo(1);
        }
    }
}
