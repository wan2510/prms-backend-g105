package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import com.g105.prms_backend.model.dto.timesheet.CreateTimesheetRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDecisionRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.Timesheet;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.TimesheetRepository;

/**
 * Unit test cho {@link TimesheetService} — BF-07. Trọng tâm: chỉ ghi giờ cho
 * dự án mình có assignment, 1 bản ghi/staff/project/ngày, TL và PM có phạm vi
 * duyệt khác nhau (theo team vs theo dự án sở hữu), và bản ghi đã
 * APPROVED/REJECTED không sửa/xoá được (GBR-07).
 */
@ExtendWith(MockitoExtension.class)
class TimesheetServiceTest {

    @Mock private TimesheetRepository timesheetRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private CurrentUserService currentUser;

    private TimesheetService service;

    private static final Integer STAFF_ID = 10;
    private static final Integer TL_STAFF_ID = 5;
    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new TimesheetService(timesheetRepo, assignmentRepo, projectRepo, currentUser);
    }

    private StaffMember staff() {
        return StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build();
    }

    private CreateTimesheetRequest validCreateReq() {
        CreateTimesheetRequest req = new CreateTimesheetRequest();
        req.setProjectId(100L);
        req.setWorkDate(LocalDate.of(2026, 2, 1));
        req.setLoggedHours(new BigDecimal("8"));
        req.setNote("Làm task A");
        return req;
    }

    @Nested
    class Create {

        @Test
        void whenProjectNotFound_throwsNotFound() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(projectRepo.findById(100L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(timesheetRepo, never()).save(any());
        }

        @Test
        void whenNotAssignedToProject_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(projectRepo.findById(100L)).thenReturn(Optional.of(Project.builder().projectId(100L).build()));
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(Collections.emptyList());

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenDuplicateForSameDayAndProject_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            Project project = Project.builder().projectId(100L).build();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            Assignment a = Assignment.builder().assignmentId(1L).project(project).build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(List.of(a));
            when(timesheetRepo.existsByStaff_StaffIdAndProject_ProjectIdAndWorkDateAndDeletedFalse(
                STAFF_ID, 100L, LocalDate.of(2026, 2, 1))).thenReturn(true);

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(timesheetRepo, never()).save(any());
        }

        @Test
        void whenValid_savesWithSubmittedStatus() {
            when(currentUser.getStaff()).thenReturn(staff());
            Project project = Project.builder().projectId(100L).projectName("P1").build();
            when(projectRepo.findById(100L)).thenReturn(Optional.of(project));
            Assignment a = Assignment.builder().assignmentId(1L).project(project).build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(List.of(a));
            when(timesheetRepo.existsByStaff_StaffIdAndProject_ProjectIdAndWorkDateAndDeletedFalse(
                STAFF_ID, 100L, LocalDate.of(2026, 2, 1))).thenReturn(false);
            when(timesheetRepo.save(any(Timesheet.class))).thenAnswer(inv -> inv.getArgument(0));

            TimesheetDto dto = service.create(validCreateReq());

            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
        }
    }

    @Nested
    class Delete {

        @Test
        void whenNotOwner_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(staff());
            Timesheet ts = Timesheet.builder().timesheetId(1L)
                .staff(StaffMember.builder().staffId(999).build())
                .status("SUBMITTED").deleted(false).build();
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));

            assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenAlreadyApproved_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            Timesheet ts = Timesheet.builder().timesheetId(1L).staff(staff())
                .status("APPROVED").deleted(false).build();
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));

            assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(timesheetRepo, never()).save(any());
        }

        @Test
        void whenValid_softDeletes() {
            when(currentUser.getStaff()).thenReturn(staff());
            Timesheet ts = Timesheet.builder().timesheetId(1L).staff(staff())
                .status("SUBMITTED").deleted(false).build();
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));
            when(timesheetRepo.save(any(Timesheet.class))).thenAnswer(inv -> inv.getArgument(0));

            service.delete(1L);

            assertThat(ts.isDeleted()).isTrue();
        }
    }

    @Nested
    class ListForReview {

        @Test
        void pmScope_usesProjectOwnerQuery() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(PM_STAFF_ID).build());
            when(timesheetRepo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByWorkDateDesc(PM_STAFF_ID))
                .thenReturn(Collections.emptyList());

            service.listForReview("PM", null);

            verify(timesheetRepo).findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByWorkDateDesc(PM_STAFF_ID);
        }

        @Test
        void tlScope_usesTeamLeadQuery() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            when(timesheetRepo.findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(TL_STAFF_ID))
                .thenReturn(Collections.emptyList());

            service.listForReview("TL", null);

            verify(timesheetRepo).findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(TL_STAFF_ID);
        }

        @Test
        void filtersByStatusCaseInsensitive() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            Timesheet submitted = Timesheet.builder().timesheetId(1L).status("SUBMITTED").build();
            Timesheet approved = Timesheet.builder().timesheetId(2L).status("APPROVED").build();
            when(timesheetRepo.findByStaff_Team_TeamLead_StaffIdAndDeletedFalseOrderByWorkDateDesc(TL_STAFF_ID))
                .thenReturn(List.of(submitted, approved));

            List<TimesheetDto> result = service.listForReview("TL", "submitted");

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class Decide {

        private Timesheet submittedTsInMyTeam() {
            StaffMember s = StaffMember.builder().staffId(STAFF_ID)
                .team(Team.builder().teamId(1)
                    .teamLead(StaffMember.builder().staffId(TL_STAFF_ID).build()).build())
                .build();
            return Timesheet.builder().timesheetId(1L).staff(s).status("SUBMITTED").build();
        }

        @Test
        void whenTlNotLeadingStaffTeam_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(submittedTsInMyTeam()));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, "TL", req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenPmNotOwnerOfProject_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            Timesheet ts = Timesheet.builder().timesheetId(1L)
                .project(Project.builder().projectId(100L)
                    .ownerPm(StaffMember.builder().staffId(PM_STAFF_ID).build()).build())
                .status("SUBMITTED").build();
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, "PM", req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenAlreadyDecided_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            Timesheet ts = submittedTsInMyTeam();
            ts.setStatus("APPROVED");
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, "TL", req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(timesheetRepo, never()).save(any());
        }

        @Test
        void whenRejectWithoutReason_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(submittedTsInMyTeam()));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("REJECT");
            req.setRejectReason("");

            assertThatThrownBy(() -> service.decide(1L, "TL", req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(timesheetRepo, never()).save(any());
        }

        @Test
        void whenDecisionInvalid_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(submittedTsInMyTeam()));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("MAYBE");

            assertThatThrownBy(() -> service.decide(1L, "TL", req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenApprove_setsApprovedAndClearsRejectReason() {
            StaffMember tlReviewer = StaffMember.builder().staffId(TL_STAFF_ID).fullName("TL Tran").build();
            when(currentUser.getStaff()).thenReturn(tlReviewer);
            Timesheet ts = submittedTsInMyTeam();
            ts.setRejectReason("Lý do từ chối cũ (đang sửa lại)");
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(ts));
            when(timesheetRepo.save(any(Timesheet.class))).thenAnswer(inv -> inv.getArgument(0));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("approve"); // chữ thường -> service tự uppercase

            TimesheetDto dto = service.decide(1L, "TL", req);

            assertThat(dto.getStatus()).isEqualTo("APPROVED");
            assertThat(dto.getRejectReason()).isNull();
            assertThat(dto.getReviewedByName()).isEqualTo("TL Tran");
        }

        @Test
        void whenReject_setsRejectedWithReason() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_STAFF_ID).build());
            when(timesheetRepo.findById(1L)).thenReturn(Optional.of(submittedTsInMyTeam()));
            when(timesheetRepo.save(any(Timesheet.class))).thenAnswer(inv -> inv.getArgument(0));

            TimesheetDecisionRequest req = new TimesheetDecisionRequest();
            req.setDecision("REJECT");
            req.setRejectReason("Giờ ghi không khớp thực tế");

            TimesheetDto dto = service.decide(1L, "TL", req);

            assertThat(dto.getStatus()).isEqualTo("REJECTED");
            assertThat(dto.getRejectReason()).isEqualTo("Giờ ghi không khớp thực tế");
        }
    }

    @Nested
    class MyProjectOptions {

        @Test
        void dedupesProjectsAcrossMultipleAssignments() {
            when(currentUser.getStaff()).thenReturn(staff());
            Project p1 = Project.builder().projectId(1L).projectName("P1").build();
            Assignment a1 = Assignment.builder().assignmentId(1L).project(p1).build();
            Assignment a2 = Assignment.builder().assignmentId(2L).project(p1).build(); // cùng dự án
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(STAFF_ID)).thenReturn(List.of(a1, a2));

            var result = service.myProjectOptions();

            assertThat(result).hasSize(1);
        }
    }
}
