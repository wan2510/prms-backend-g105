package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Report;
import com.g105.prms_backend.model.entity.ReportType;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ReportRepository;
import com.g105.prms_backend.repository.ReportTypeRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link ReportService} — SCR-39/40/41/42. Dùng
 * SecurityContextHolder trực tiếp (không CurrentUserService), cùng pattern
 * login()/lenient() như ConflictServiceTest.
 *
 * <p>Trọng tâm: {@code inScope()} — phạm vi dữ liệu khác nhau theo role (TL
 * theo team, PM theo dự án sở hữu, còn lại xem hết), và
 * {@code review()} map REJECT thành {@code "ARCHIVED"} chứ KHÔNG PHẢI
 * {@code "REJECTED"} (cột status DB không có giá trị này).
 */
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock private ReportRepository reportRepo;
    @Mock private ReportTypeRepository reportTypeRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private AuditLogRepository auditLogRepo;

    private ReportService service;

    private static final String USERNAME = "user1";

    @BeforeEach
    void setUp() {
        service = new ReportService(reportRepo, reportTypeRepo, projectRepo, userRepo, auditLogRepo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login(UserAccount account) {
        org.mockito.Mockito.lenient().when(userRepo.findByUsernameAndDeletedFalse(USERNAME))
            .thenReturn(Optional.of(account));

        Authentication auth = new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of());
        SecurityContext context = mock(SecurityContext.class);
        org.mockito.Mockito.lenient().when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
    }

    private UserAccount accountWithRole(String roleCode, StaffMember staff) {
        Role role = Role.builder().roleId(1).code(roleCode).build();
        return UserAccount.builder().userId(1).role(role).staff(staff).build();
    }

    private Report reportBy(StaffMember sender, Project project) {
        return Report.builder().reportId(1L).senderStaff(sender).project(project)
            .status("SENT").summary("Báo cáo tuần").build();
    }

    @Nested
    class ListScope {

        @Test
        void asHr_seesAllReportsRegardlessOfOwnership() {
            StaffMember hr = StaffMember.builder().staffId(1).build();
            login(accountWithRole("HR", hr));
            Report others = reportBy(StaffMember.builder().staffId(999).build(), null);
            when(reportRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(others));

            List<ReportDto> result = service.list(null, null, null);

            assertThat(result).hasSize(1);
        }

        @Test
        void asTeamLead_seesOwnTeamReportsOnly() {
            Team myTeam = Team.builder().teamId(1).build();
            StaffMember tl = StaffMember.builder().staffId(1).team(myTeam).build();
            login(accountWithRole("TEAM_LEAD", tl));

            StaffMember teamMember = StaffMember.builder().staffId(2).team(myTeam).build();
            StaffMember outsider = StaffMember.builder().staffId(3)
                .team(Team.builder().teamId(99).build()).build();
            Report inTeam = reportBy(teamMember, null);
            Report outsiderReport = reportBy(outsider, null);
            when(reportRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(inTeam, outsiderReport));

            List<ReportDto> result = service.list(null, null, null);

            assertThat(result).hasSize(1);
        }

        @Test
        void asTeamLead_alwaysSeesOwnReportEvenOutsideTeamCheck() {
            StaffMember tl = StaffMember.builder().staffId(1).team(null).build(); // không có team
            login(accountWithRole("TEAM_LEAD", tl));
            Report ownReport = reportBy(tl, null); // report của chính TL
            when(reportRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(ownReport));

            List<ReportDto> result = service.list(null, null, null);

            assertThat(result).hasSize(1);
        }

        @Test
        void asProjectManager_seesReportsOfOwnedProjectsOnly() {
            StaffMember pm = StaffMember.builder().staffId(1).build();
            login(accountWithRole("PROJECT_MANAGER", pm));

            Project myProject = Project.builder().projectId(100L).ownerPm(pm).build();
            Project otherProject = Project.builder().projectId(200L)
                .ownerPm(StaffMember.builder().staffId(999).build()).build();
            Report inMyProject = reportBy(StaffMember.builder().staffId(50).build(), myProject);
            Report inOtherProject = reportBy(StaffMember.builder().staffId(51).build(), otherProject);
            when(reportRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(inMyProject, inOtherProject));

            List<ReportDto> result = service.list(null, null, null);

            assertThat(result).hasSize(1);
        }

        @Test
        void filtersByStatusTypeAndProjectId() {
            StaffMember hr = StaffMember.builder().staffId(1).build();
            login(accountWithRole("HR", hr));

            ReportType weekly = ReportType.builder().reportTypeId(1).code("WEEKLY").build();
            Project p = Project.builder().projectId(100L).build();
            Report match = Report.builder().reportId(1L).status("SENT").reportType(weekly).project(p).build();
            Report wrongStatus = Report.builder().reportId(2L).status("RECEIVED").reportType(weekly).project(p).build();
            when(reportRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(match, wrongStatus));

            List<ReportDto> result = service.list("sent", "weekly", 100L);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getReportId()).isEqualTo(1L);
        }
    }

    @Nested
    class Detail {

        @Test
        void whenNotFound_throwsNotFound() {
            login(accountWithRole("HR", StaffMember.builder().staffId(1).build()));
            when(reportRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.detail(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenOutOfScope_throwsForbidden() {
            StaffMember pm = StaffMember.builder().staffId(1).build();
            login(accountWithRole("PROJECT_MANAGER", pm));
            Project otherProject = Project.builder().projectId(200L)
                .ownerPm(StaffMember.builder().staffId(999).build()).build();
            Report r = reportBy(StaffMember.builder().staffId(50).build(), otherProject);
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));

            assertThatThrownBy(() -> service.detail(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Nested
    class Create {

        @Test
        void whenTypeCodeInvalid_throwsBadRequest() {
            login(accountWithRole("STAFF", StaffMember.builder().staffId(1).build()));
            when(reportTypeRepo.findAll()).thenReturn(Collections.emptyList());

            CreateReportRequest req = new CreateReportRequest();
            req.setTypeCode("BOGUS");
            req.setSummary("Nội dung");

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(reportRepo, never()).save(any());
        }

        @Test
        void whenProjectIdInvalid_throwsNotFound() {
            login(accountWithRole("STAFF", StaffMember.builder().staffId(1).build()));
            when(reportTypeRepo.findAll()).thenReturn(List.of(
                ReportType.builder().reportTypeId(1).code("WEEKLY").build()));
            when(projectRepo.findById(100L)).thenReturn(Optional.empty());

            CreateReportRequest req = new CreateReportRequest();
            req.setTypeCode("weekly");
            req.setProjectId(100L);
            req.setSummary("Nội dung");

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenValid_savesWithSentStatus() {
            login(accountWithRole("STAFF", StaffMember.builder().staffId(1).build()));
            when(reportTypeRepo.findAll()).thenReturn(List.of(
                ReportType.builder().reportTypeId(1).code("WEEKLY").build()));
            when(reportRepo.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateReportRequest req = new CreateReportRequest();
            req.setTypeCode("WEEKLY");
            req.setSummary("Nội dung tuần này");

            ReportDto dto = service.create(req);

            assertThat(dto.getStatus()).isEqualTo("SENT");
        }
    }

    @Nested
    class Update {

        @Test
        void whenNotOwner_throwsForbidden() {
            login(accountWithRole("STAFF", StaffMember.builder().staffId(999).build()));
            Report r = reportBy(StaffMember.builder().staffId(1).build(), null);
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));

            assertThatThrownBy(() -> service.update(1L, new CreateReportRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenAlreadyReviewed_throwsConflict() {
            StaffMember me = StaffMember.builder().staffId(1).build();
            login(accountWithRole("STAFF", me));
            Report r = reportBy(me, null);
            r.setStatus("RECEIVED"); // đã được RM duyệt
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));

            assertThatThrownBy(() -> service.update(1L, new CreateReportRequest()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(reportRepo, never()).save(any());
        }

        @Test
        void whenValid_updatesTypeAndSummary() {
            StaffMember me = StaffMember.builder().staffId(1).build();
            login(accountWithRole("STAFF", me));
            Report r = reportBy(me, null);
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));
            when(reportTypeRepo.findAll()).thenReturn(List.of(
                ReportType.builder().reportTypeId(2).code("MONTHLY").build()));
            when(reportRepo.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateReportRequest req = new CreateReportRequest();
            req.setTypeCode("MONTHLY");
            req.setSummary("Nội dung mới");

            ReportDto dto = service.update(1L, req);

            assertThat(dto.getType()).isEqualTo("MONTHLY");
            assertThat(dto.getSummary()).isEqualTo("Nội dung mới");
        }
    }

    @Nested
    class Review {

        @Test
        void whenAlreadyProcessed_throwsConflict() {
            Report r = Report.builder().reportId(1L).status("RECEIVED").build();
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));

            ReviewReportRequest req = new ReviewReportRequest();
            req.setAction("APPROVE");

            assertThatThrownBy(() -> service.review(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(reportRepo, never()).save(any());
        }

        @Test
        void whenApprove_setsReceivedStatus() {
            login(accountWithRole("RESOURCE_MANAGER", StaffMember.builder().staffId(1).build()));
            Report r = Report.builder().reportId(1L).status("SENT").build();
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));
            when(reportRepo.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

            ReviewReportRequest req = new ReviewReportRequest();
            req.setAction("APPROVE");

            ReportDto dto = service.review(1L, req);

            assertThat(dto.getStatus()).isEqualTo("RECEIVED");
        }

        @Test
        void whenReject_setsArchivedStatusNotRejected() {
            // Điểm mấu chốt: DB không có giá trị "REJECTED", từ chối phải map thành "ARCHIVED".
            login(accountWithRole("RESOURCE_MANAGER", StaffMember.builder().staffId(1).build()));
            Report r = Report.builder().reportId(1L).status("SENT").build();
            when(reportRepo.findById(1L)).thenReturn(Optional.of(r));
            when(reportRepo.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

            ReviewReportRequest req = new ReviewReportRequest();
            req.setAction("REJECT");
            req.setReviewNote("Thiếu số liệu");

            ReportDto dto = service.review(1L, req);

            assertThat(dto.getStatus())
                .isEqualTo("ARCHIVED")
                .isNotEqualTo("REJECTED");
        }
    }
}
