package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link StaffSelfService} — dữ liệu tổng hợp cho màn hình Staff
 * xem việc/dashboard của chính mình. Dùng SecurityContextHolder trực tiếp
 * (không qua CurrentUserService), cùng pattern login()/lenient() như
 * ConflictServiceTest.
 */
@ExtendWith(MockitoExtension.class)
class StaffSelfServiceTest {

    @Mock private AssignmentRepository assignmentRepo;
    @Mock private SkillUpdateRequestRepository skillRequestRepo;
    @Mock private UserAccountRepository userRepo;

    private StaffSelfService service;

    private static final Integer STAFF_ID = 10;
    private static final String USERNAME = "staff01";

    @BeforeEach
    void setUp() {
        service = new StaffSelfService(assignmentRepo, skillRequestRepo, userRepo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login() {
        StaffMember staff = StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build();
        UserAccount account = UserAccount.builder().userId(1).staff(staff).build();
        org.mockito.Mockito.lenient().when(userRepo.findByUsernameAndDeletedFalse(USERNAME))
            .thenReturn(Optional.of(account));

        Authentication auth = new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of());
        SecurityContext context = mock(SecurityContext.class);
        org.mockito.Mockito.lenient().when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
    }

    @Nested
    class GetMyAssignments {

        @Test
        void mapsFieldsCorrectlyIncludingProjectManagerName() {
            login();
            StaffMember pm = StaffMember.builder().staffId(20).fullName("PM Tran").build();
            Project project = Project.builder()
                .projectId(100L).projectCode("PRJ-01").projectName("Dự án X").ownerPm(pm).build();
            StaffMember me = StaffMember.builder().staffId(STAFF_ID).build();

            Assignment a = Assignment.builder()
                .assignmentId(1L).project(project).staff(me)
                .allocationPercent(new BigDecimal("50"))
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 3, 1))
                .status("Confirmed")
                .build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(List.of(a));

            List<MyAssignmentDto> result = service.getMyAssignments();

            assertThat(result).hasSize(1);
            MyAssignmentDto dto = result.get(0);
            assertThat(dto.getProjectName()).isEqualTo("Dự án X");
            assertThat(dto.getProjectManagerName()).isEqualTo("PM Tran");
        }

        @Test
        void whenProjectNull_stillMapsWithoutNpe() {
            login();
            Assignment a = Assignment.builder()
                .assignmentId(1L).project(null).staff(StaffMember.builder().staffId(STAFF_ID).build())
                .allocationPercent(new BigDecimal("30"))
                .build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(List.of(a));

            List<MyAssignmentDto> result = service.getMyAssignments();

            assertThat(result.get(0).getProjectName()).isNull();
        }
    }

    @Nested
    class GetMyUpcomingAssignments {

        @Test
        void excludesAssignmentsEndedBeforeToday() {
            login();
            Project project = Project.builder().projectId(1L).projectName("P").build();
            StaffMember me = StaffMember.builder().staffId(STAFF_ID).build();

            Assignment ended = Assignment.builder()
                .assignmentId(1L).project(project).staff(me)
                .endDate(LocalDate.now().minusDays(5)).build();
            Assignment ongoing = Assignment.builder()
                .assignmentId(2L).project(project).staff(me)
                .endDate(LocalDate.now().plusDays(5)).build();
            Assignment noEndDate = Assignment.builder()
                .assignmentId(3L).project(project).staff(me)
                .endDate(null).build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID))
                .thenReturn(List.of(ended, ongoing, noEndDate));

            List<MyAssignmentDto> result = service.getMyUpcomingAssignments();

            assertThat(result).hasSize(2);
            assertThat(result).extracting(MyAssignmentDto::getAssignmentId).containsExactly(2L, 3L);
        }
    }

    @Nested
    class GetDashboard {

        @Test
        void aggregatesAllFourMetricsCorrectly() {
            login();
            Project p1 = Project.builder().projectId(1L).build();
            Project p2 = Project.builder().projectId(2L).build();
            Assignment active1 = Assignment.builder().assignmentId(1L).project(p1).build();
            Assignment active2 = Assignment.builder().assignmentId(2L).project(p2).build();
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(List.of(active1, active2));
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(new BigDecimal("75"));

            Assignment futureAssignment = Assignment.builder()
                .assignmentId(3L).startDate(LocalDate.now().plusDays(10)).build();
            Assignment pastAssignment = Assignment.builder()
                .assignmentId(4L).startDate(LocalDate.now().minusDays(10)).build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID))
                .thenReturn(List.of(futureAssignment, pastAssignment));

            SkillUpdateRequest openReq = SkillUpdateRequest.builder()
                .skillRequestId(1L).status("PENDING").build();
            SkillUpdateRequest closedReq = SkillUpdateRequest.builder()
                .skillRequestId(2L).status("PASSED").build();
            when(skillRequestRepo.findByStaff(STAFF_ID)).thenReturn(List.of(openReq, closedReq));

            StaffDashboardDto dto = service.getDashboard();

            assertThat(dto.getActiveProjectCount()).isEqualTo(2);
            assertThat(dto.getTotalAllocationPercent()).isEqualTo(75);
            assertThat(dto.getUpcomingAssignmentCount()).isEqualTo(1);
            assertThat(dto.getOpenSkillRequestCount()).isEqualTo(1);
        }

        @Test
        void whenSumAllocationNull_defaultsToZero() {
            login();
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(Collections.emptyList());
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(null);
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findByStaff(STAFF_ID)).thenReturn(Collections.emptyList());

            StaffDashboardDto dto = service.getDashboard();

            assertThat(dto.getTotalAllocationPercent()).isZero();
        }

        @Test
        void countsDistinctProjectsOnlyOnce() {
            // 2 assignment cùng project -> chỉ tính 1 dự án active.
            login();
            Project sameProject = Project.builder().projectId(1L).build();
            Assignment a1 = Assignment.builder().assignmentId(1L).project(sameProject).build();
            Assignment a2 = Assignment.builder().assignmentId(2L).project(sameProject).build();
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(List.of(a1, a2));
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findByStaff(STAFF_ID)).thenReturn(Collections.emptyList());

            StaffDashboardDto dto = service.getDashboard();

            assertThat(dto.getActiveProjectCount()).isEqualTo(1);
        }
    }
}
