package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.leave.CreateLeaveRequestRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionResponse;
import com.g105.prms_backend.model.dto.leave.LeaveRequestDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.LeaveRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.LeaveRequestRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link LeaveRequestService}. Điểm dễ nhầm nhất trong service
 * này: DB lưu trạng thái đã duyệt là {@code "ACCEPTED"}, KHÔNG PHẢI
 * {@code "APPROVED"} — test cố tình khẳng định đúng chuỗi này ở vài chỗ để
 * khoá lại, tránh tái diễn lỗi cũ đã từng khiến chốt trùng lịch với đơn đã
 * duyệt bị vô hiệu (ghi rõ trong Javadoc của LeaveRequestRepository).
 */
@ExtendWith(MockitoExtension.class)
class LeaveRequestServiceTest {

    @Mock private LeaveRequestRepository leaveRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;
    @Mock private ConflictService conflictService;

    private LeaveRequestService service;

    private static final Integer STAFF_ID = 10;
    private static final Integer TL_STAFF_ID = 5;

    @BeforeEach
    void setUp() {
        service = new LeaveRequestService(leaveRepo, assignmentRepo, currentUser, audit, conflictService);
    }

    private StaffMember staff() {
        return StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build();
    }

    private StaffMember tlStaff() {
        return StaffMember.builder().staffId(TL_STAFF_ID).fullName("TL Tran").build();
    }

    private Team teamLedBy(StaffMember tl) {
        return Team.builder().teamId(1).teamName("Team A").teamLead(tl).build();
    }

    private CreateLeaveRequestRequest validCreateReq() {
        CreateLeaveRequestRequest req = new CreateLeaveRequestRequest();
        req.setType("ANNUAL");
        req.setStartDate(LocalDate.now().plusDays(5));
        req.setEndDate(LocalDate.now().plusDays(10));
        req.setReason("Nghỉ phép năm");
        return req;
    }

    @Nested
    class Create {

        @Test
        void whenEndDateBeforeStartDate_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(staff());
            CreateLeaveRequestRequest req = validCreateReq();
            req.setEndDate(req.getStartDate().minusDays(1));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(leaveRepo, never()).save(any());
        }

        @Test
        void whenStartDateInPast_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(staff());
            CreateLeaveRequestRequest req = validCreateReq();
            req.setStartDate(LocalDate.now().minusDays(1));
            req.setEndDate(LocalDate.now().plusDays(5));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenOverlappingExistingRequest_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.existsOverlapping(eq(STAFF_ID), any(), any())).thenReturn(true);

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(leaveRepo, never()).save(any());
        }

        @Test
        void whenValid_savesWithPendingStatus() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.existsOverlapping(eq(STAFF_ID), any(), any())).thenReturn(false);
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> {
                LeaveRequest l = inv.getArgument(0);
                l.setLeaveRequestId(1L);
                return l;
            });

            LeaveRequestDto dto = service.create(validCreateReq());

            assertThat(dto.getStatus()).isEqualTo(HrStatus.LEAVE_PENDING);
            verify(audit).log(any(), eq("LeaveRequest"), eq(1L), eq("CREATE"), eq(null), any());
        }
    }

    @Nested
    class Update {

        private LeaveRequest existing(String status) {
            return LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff())
                .startDate(LocalDate.now().plusDays(5)).endDate(LocalDate.now().plusDays(10))
                .status(status).deleted(false)
                .build();
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.LEAVE_PENDING)));

            assertThatThrownBy(() -> service.update(1L, validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenNotPending_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.LEAVE_APPROVED)));

            assertThatThrownBy(() -> service.update(1L, validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenValid_updatesFieldsAndUsesExcludingOverlapCheck() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.LEAVE_PENDING)));
            when(leaveRepo.existsOverlappingExcluding(eq(STAFF_ID), eq(1L), any(), any())).thenReturn(false);
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateLeaveRequestRequest req = validCreateReq();
            req.setReason("Lý do mới");

            LeaveRequestDto dto = service.update(1L, req);

            assertThat(dto.getReason()).isEqualTo("Lý do mới");
            // Phải dùng bản loại trừ chính nó, KHÔNG dùng existsOverlapping thường
            // (nếu không sẽ tự chặn chính đơn đang sửa).
            verify(leaveRepo, never()).existsOverlapping(any(), any(), any());
        }
    }

    @Nested
    class Cancel {

        @Test
        void whenPending_setsCancelledStatus() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_PENDING).build();
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveRequestDto dto = service.cancel(1L);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.LEAVE_CANCELLED);
        }

        @Test
        void whenAlreadyDecided_throwsConflict() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_APPROVED).build();
            when(currentUser.getStaff()).thenReturn(staff());
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));

            assertThatThrownBy(() -> service.cancel(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }
    }

    @Nested
    class Decide {

        private LeaveRequest pendingRequestOfStaffInTlTeam() {
            StaffMember s = StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff")
                .team(teamLedBy(tlStaff())).build();
            return LeaveRequest.builder()
                .leaveRequestId(1L).staff(s)
                .startDate(LocalDate.now().plusDays(5)).endDate(LocalDate.now().plusDays(10))
                .status(HrStatus.LEAVE_PENDING)
                .build();
        }

        @Test
        void whenNotPending_throwsConflict() {
            LeaveRequest l = pendingRequestOfStaffInTlTeam();
            l.setStatus(HrStatus.LEAVE_APPROVED);
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenTlNotLeadingStaffTeam_throwsForbidden() {
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(pendingRequestOfStaffInTlTeam()));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenRejectWithoutReason_throwsBadRequest() {
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(pendingRequestOfStaffInTlTeam()));
            when(currentUser.getStaff()).thenReturn(tlStaff());

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("REJECT");
            req.setReason("");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(leaveRepo, never()).save(any());
        }

        @Test
        void whenApprove_setsAcceptedStatusNotApprovedString() {
            // Điểm mấu chốt: DB dùng "ACCEPTED", không phải "APPROVED".
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(pendingRequestOfStaffInTlTeam()));
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(Collections.emptyList());
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("APPROVE");

            LeaveDecisionResponse resp = service.decide(1L, req);

            assertThat(resp.getRequest().getStatus())
                .isEqualTo("ACCEPTED")
                .isEqualTo(HrStatus.LEAVE_APPROVED)
                .isNotEqualTo("APPROVED");
        }

        @Test
        void whenApproveWithOverlappingAssignment_returnsWarningAndCreatesConflict() {
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(pendingRequestOfStaffInTlTeam()));
            when(currentUser.getStaff()).thenReturn(tlStaff());

            Assignment overlapping = Assignment.builder()
                .assignmentId(1L).project(Project.builder().projectId(100L).projectName("Dự án X").build())
                .startDate(LocalDate.now().plusDays(6)).endDate(LocalDate.now().plusDays(20))
                .build();
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(List.of(overlapping));
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("APPROVE");

            LeaveDecisionResponse resp = service.decide(1L, req);

            assertThat(resp.getWarning()).isNotNull();
            assertThat(resp.getAffectedAssignments()).hasSize(1);
            verify(conflictService).createLeaveConflict(eq(STAFF_ID), any());
        }

        @Test
        void whenReject_doesNotCheckAssignmentsOrCreateConflict() {
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(pendingRequestOfStaffInTlTeam()));
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setDecision("REJECT");
            req.setReason("Không đủ nhân sự thay thế");

            LeaveDecisionResponse resp = service.decide(1L, req);

            assertThat(resp.getRequest().getStatus()).isEqualTo(HrStatus.LEAVE_REJECTED);
            assertThat(resp.getWarning()).isNull();
            verify(assignmentRepo, never()).findActiveByStaff(any());
            verify(conflictService, never()).createLeaveConflict(any(), any());
        }
    }

    @Nested
    class Reopen {

        @Test
        void whenStatusStillPending_throwsConflict() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_PENDING).build();
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setReason("Cần xem lại");

            assertThatThrownBy(() -> service.reopen(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenReasonMissing_throwsBadRequest() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_APPROVED).build();
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));

            assertThatThrownBy(() -> service.reopen(1L, null))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenValid_resetsToPendingAndClearsDecision() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_APPROVED)
                .decidedBy(tlStaff()).build();
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setReason("RM muốn TL xem lại");

            LeaveRequestDto dto = service.reopen(1L, req);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.LEAVE_PENDING);
            assertThat(dto.getDecisionReason()).startsWith("[RM yêu cầu xem xét lại]");
            assertThat(dto.getDecidedByName()).isNull();
        }

        @Test
        void whenReasonExceeds300Chars_truncatesToFit() {
            LeaveRequest l = LeaveRequest.builder()
                .leaveRequestId(1L).staff(staff()).status(HrStatus.LEAVE_APPROVED).build();
            when(leaveRepo.findById(1L)).thenReturn(Optional.of(l));
            when(leaveRepo.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            LeaveDecisionRequest req = new LeaveDecisionRequest();
            req.setReason("a".repeat(400));

            LeaveRequestDto dto = service.reopen(1L, req);

            // reject_reason giới hạn 300 ký tự ở DB, endpoint này không chạy @Valid
            // nên service phải tự cắt.
            assertThat(dto.getDecisionReason()).hasSize(300);
        }
    }
}
