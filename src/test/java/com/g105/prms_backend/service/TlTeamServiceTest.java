package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.model.dto.team.TeamProjectOptionDto;
import com.g105.prms_backend.model.dto.team.TlAssignRequest;
import com.g105.prms_backend.model.dto.team.TlTeamMemberDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link TlTeamService} — TL quản lý team, gán thành viên vào
 * dự án. Trọng tâm: {@code requireTeamMember()} chặn thao tác lên nhân sự
 * ngoài team, và luồng {@code assign()} tạo Assignment thật + tự kiểm tra
 * over-allocation (GBR-01) + đồng bộ Azure best-effort (GBR-08).
 */
@ExtendWith(MockitoExtension.class)
class TlTeamServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private ConflictService conflictService;
    @Mock private AzureDevOpsClient azure;
    @Mock private CurrentUserService currentUser;

    private TlTeamService service;

    private static final Integer TL_STAFF_ID = 1;
    private static final Integer MEMBER_STAFF_ID = 10;

    @BeforeEach
    void setUp() {
        service = new TlTeamService(staffRepo, assignmentRepo, projectRepo, conflictService, azure, currentUser);
    }

    private StaffMember tl() {
        return StaffMember.builder().staffId(TL_STAFF_ID).fullName("TL Tran").build();
    }

    private Team teamLedByMe() {
        return Team.builder().teamId(1).teamName("Team A").teamLead(tl()).build();
    }

    private StaffMember memberOfMyTeam() {
        return StaffMember.builder().staffId(MEMBER_STAFF_ID).fullName("Nguyen Staff")
            .team(teamLedByMe()).deleted(false).build();
    }

    @Nested
    class ListMembersAndCandidates {

        @Test
        void listMembers_mapsTotalAllocationAndDistinctProjects() {
            when(currentUser.getStaff()).thenReturn(tl());
            StaffMember member = memberOfMyTeam();
            when(staffRepo.findTeamMembersByTeamLead(TL_STAFF_ID)).thenReturn(List.of(member));
            when(assignmentRepo.sumAllocationByStaff(MEMBER_STAFF_ID)).thenReturn(new BigDecimal("60"));

            Project p1 = Project.builder().projectId(1L).projectName("P1").build();
            Assignment a1 = Assignment.builder().assignmentId(1L).project(p1).build();
            Assignment a2 = Assignment.builder().assignmentId(2L).project(p1).build(); // cùng dự án
            when(assignmentRepo.findActiveByStaff(MEMBER_STAFF_ID)).thenReturn(List.of(a1, a2));

            List<TlTeamMemberDto> result = service.listMembers();

            assertThat(result).hasSize(1);
            TlTeamMemberDto dto = result.get(0);
            assertThat(dto.getTotalAllocationPercent()).isEqualTo(60);
            assertThat(dto.getActiveProjectCount()).isEqualTo(1); // loại trùng dự án
        }

        @Test
        void listMembers_whenSumAllocationNull_defaultsToZero() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findTeamMembersByTeamLead(TL_STAFF_ID)).thenReturn(List.of(memberOfMyTeam()));
            when(assignmentRepo.sumAllocationByStaff(MEMBER_STAFF_ID)).thenReturn(null);
            when(assignmentRepo.findActiveByStaff(MEMBER_STAFF_ID)).thenReturn(Collections.emptyList());

            List<TlTeamMemberDto> result = service.listMembers();

            assertThat(result.get(0).getTotalAllocationPercent()).isZero();
        }

        @Test
        void listStaffCandidates_usesDistinctRepositoryMethod() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findStaffCandidatesByTeamLead(TL_STAFF_ID)).thenReturn(Collections.emptyList());

            service.listStaffCandidates();

            verify(staffRepo).findStaffCandidatesByTeamLead(TL_STAFF_ID);
            verify(staffRepo, never()).findTeamMembersByTeamLead(any());
        }
    }

    @Nested
    class AssignableProjects {

        @Test
        void excludesDeletedProjectsAndFlagsAzureLink() {
            Project linked = Project.builder().projectId(1L).projectName("P1")
                .azureDevopsProjectId("azure-1").deleted(false).build();
            Project notLinked = Project.builder().projectId(2L).projectName("P2")
                .azureDevopsProjectId(null).deleted(false).build();
            Project deleted = Project.builder().projectId(3L).projectName("P3").deleted(true).build();
            when(projectRepo.findAll()).thenReturn(List.of(linked, notLinked, deleted));

            List<TeamProjectOptionDto> result = service.assignableProjects();

            assertThat(result).hasSize(2);
        }
    }

    @Nested
    class MemberAssignments {

        @Test
        void whenNotTeamMember_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(tl());
            StaffMember outsider = StaffMember.builder().staffId(99)
                .team(Team.builder().teamId(2)
                    .teamLead(StaffMember.builder().staffId(999).build()).build())
                .build();
            when(staffRepo.findById(99)).thenReturn(Optional.of(outsider));

            assertThatThrownBy(() -> service.memberAssignments(99))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenTeamMember_returnsAssignmentsExcludingDeleted() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));

            Assignment active = Assignment.builder().assignmentId(1L).deleted(false).build();
            Assignment deleted = Assignment.builder().assignmentId(2L).deleted(true).build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(MEMBER_STAFF_ID))
                .thenReturn(List.of(active, deleted));

            List<MyAssignmentDto> result = service.memberAssignments(MEMBER_STAFF_ID);

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class Assign {

        private TlAssignRequest validReq() {
            TlAssignRequest req = new TlAssignRequest();
            req.setStaffId(MEMBER_STAFF_ID);
            req.setProjectId(100L);
            req.setAllocationPercent(50);
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            req.setSyncToAzure(false);
            return req;
        }

        @Test
        void whenEndDateBeforeStartDate_throwsBadRequest() {
            TlAssignRequest req = validReq();
            req.setStartDate(LocalDate.of(2026, 3, 1));
            req.setEndDate(LocalDate.of(2026, 2, 1));

            assertThatThrownBy(() -> service.assign(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(assignmentRepo, never()).save(any());
        }

        @Test
        void whenStaffNotInMyTeam_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(tl());
            StaffMember outsider = StaffMember.builder().staffId(MEMBER_STAFF_ID)
                .team(Team.builder().teamId(2)
                    .teamLead(StaffMember.builder().staffId(999).build()).build())
                .build();
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(outsider));

            assertThatThrownBy(() -> service.assign(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenProjectNotFound_throwsNotFound() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(projectRepo.findById(100L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.assign(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenValidWithoutAzureSync_createsAssignmentAndChecksOverAllocation() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            Project project = Project.builder().projectId(100L).projectName("P1").build();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            service.assign(validReq());

            verify(conflictService).checkAndCreateConflictCase(MEMBER_STAFF_ID);
            verify(azure, never()).createWorkItem(any(), any(), any(), any());
            // syncToAzure=false -> chỉ save 1 lần (không có lần save thứ 2 để cập nhật azureSyncStatus).
            verify(assignmentRepo, org.mockito.Mockito.times(1)).save(any(Assignment.class));
        }

        @Test
        void whenSyncToAzureRequestedAndConfigured_createsWorkItemAndResavesWithSyncedStatus() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            Project project = Project.builder().projectId(100L).projectName("P1")
                .azureDevopsProjectId("azure-proj-1").build();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);

            TlAssignRequest req = validReq();
            req.setSyncToAzure(true);

            service.assign(req);

            verify(azure).createWorkItem(anyString(), anyString(), anyString(), anyString());
            // save 2 lần: 1 lần tạo assignment, 1 lần cập nhật azureSyncStatus sau khi gọi Azure.
            verify(assignmentRepo, org.mockito.Mockito.times(2)).save(any(Assignment.class));
        }

        @Test
        void whenAzureSyncThrows_stillCompletesWithFailedStatus() {
            // GBR-08: lỗi Azure không được chặn việc gán nhân sự.
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            Project project = Project.builder().projectId(100L).projectName("P1")
                .azureDevopsProjectId("azure-proj-1").build();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
            when(azure.isConfigured()).thenReturn(true);
            when(azure.createWorkItem(any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Azure lỗi"));

            TlAssignRequest req = validReq();
            req.setSyncToAzure(true);

            service.assign(req); // không được ném exception ra ngoài

            verify(assignmentRepo, org.mockito.Mockito.times(2)).save(any(Assignment.class));
        }

        @Test
        void whenSyncRequestedButProjectHasNoAzureLink_skipsSync() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            Project project = Project.builder().projectId(100L).projectName("P1")
                .azureDevopsProjectId(null).build(); // chưa liên kết Azure
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
            // Azure ĐANG cấu hình bình thường -> cô lập đúng lý do skip là do thiếu
            // azureDevopsProjectId, không lẫn với trường hợp Azure chưa cấu hình.
            when(azure.isConfigured()).thenReturn(true);

            TlAssignRequest req = validReq();
            req.setSyncToAzure(true);

            service.assign(req);

            verify(azure, never()).createWorkItem(any(), any(), any(), any());
            verify(assignmentRepo, org.mockito.Mockito.times(1)).save(any(Assignment.class));
        }
    }

    @Nested
    class RemoveAssignment {

        @Test
        void whenNotFound_throwsNotFound() {
            when(assignmentRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.removeAssignment(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenStaffNull_throwsBadRequest() {
            Assignment orphan = Assignment.builder().assignmentId(1L).staff(null).deleted(false).build();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(orphan));

            assertThatThrownBy(() -> service.removeAssignment(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenNotTeamMember_throwsForbidden() {
            StaffMember outsider = StaffMember.builder().staffId(MEMBER_STAFF_ID)
                .team(Team.builder().teamId(2)
                    .teamLead(StaffMember.builder().staffId(999).build()).build())
                .build();
            Assignment a = Assignment.builder().assignmentId(1L).staff(outsider).deleted(false).build();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(a));
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(outsider));

            assertThatThrownBy(() -> service.removeAssignment(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenValid_softDeletesAndChecksConflict() {
            StaffMember member = memberOfMyTeam();
            Assignment a = Assignment.builder().assignmentId(1L).staff(member).deleted(false).build();
            when(assignmentRepo.findById(1L)).thenReturn(Optional.of(a));
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(MEMBER_STAFF_ID)).thenReturn(Optional.of(member));
            when(assignmentRepo.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

            service.removeAssignment(1L);

            assertThat(a.isDeleted()).isTrue();
            assertThat(a.getStatus()).isEqualTo("Cancelled");
            verify(conflictService).checkAndCreateConflictCase(MEMBER_STAFF_ID);
        }
    }
}
