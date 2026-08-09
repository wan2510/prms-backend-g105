package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.ArrayList;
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
import com.g105.prms_backend.model.dto.skill.CreateEvaluationScheduleRequest;
import com.g105.prms_backend.model.dto.skill.EvaluationScheduleDto;
import com.g105.prms_backend.model.dto.skill.RespondScheduleRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.dto.skill.TlEvaluationRequest;
import com.g105.prms_backend.model.entity.EvaluationSchedule;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.repository.EvaluationScheduleRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link EvaluationScheduleService} — UC-15: TL lên lịch đánh
 * giá kỹ năng, Staff chấp nhận/từ chối, TL ghi kết quả. Trọng tâm: giới hạn
 * số lần từ chối liên tiếp (MAX_DECLINES_PER_REQUEST=5) tự huỷ yêu cầu, và
 * việc tái sử dụng {@code SkillRequestService.getActive()/toDto()} (mock đối
 * tượng service khác thay vì repository).
 */
@ExtendWith(MockitoExtension.class)
class EvaluationScheduleServiceTest {

    @Mock private EvaluationScheduleRepository scheduleRepo;
    @Mock private SkillUpdateRequestRepository requestRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private SkillRequestService skillRequestService;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private EvaluationScheduleService service;

    private static final Integer TL_STAFF_ID = 5;
    private static final Integer STAFF_ID = 10;

    @BeforeEach
    void setUp() {
        service = new EvaluationScheduleService(scheduleRepo, requestRepo, staffRepo,
            skillsetRepo, jobLevelRepo, skillRequestService, currentUser, audit);
    }

    private StaffMember tl() {
        return StaffMember.builder().staffId(TL_STAFF_ID).fullName("TL Tran").build();
    }

    private Team teamLedByMe() {
        return Team.builder().teamId(1).teamLead(tl()).build();
    }

    private StaffMember memberOfMyTeam() {
        return StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff")
            .team(teamLedByMe()).deleted(false).build();
    }

    private Skillset activeSkill() {
        return Skillset.builder().skillsetId(1).name("Java").active(true).build();
    }

    private JobLevel activeLevel() {
        return JobLevel.builder().jobLevelId(2).name("Senior").active(true).build();
    }

    @Nested
    class Create {

        private CreateEvaluationScheduleRequest validReq() {
            CreateEvaluationScheduleRequest req = new CreateEvaluationScheduleRequest();
            req.setStaffId(STAFF_ID);
            req.setProposedTime(OffsetDateTime.now().plusDays(2));
            req.setScope("Java core");
            return req;
        }

        @Test
        void whenStaffNotInMyTeam_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(tl());
            StaffMember outsider = StaffMember.builder().staffId(STAFF_ID)
                .team(Team.builder().teamId(2)
                    .teamLead(StaffMember.builder().staffId(999).build()).build())
                .build();
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(outsider));

            assertThatThrownBy(() -> service.create(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(scheduleRepo, never()).save(any());
        }

        @Test
        void whenProposedTimeNotInFuture_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));

            CreateEvaluationScheduleRequest req = validReq();
            req.setProposedTime(OffsetDateTime.now().minusDays(1));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenStaffAlreadyHasPendingSchedule_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(scheduleRepo.existsPendingForStaff(STAFF_ID)).thenReturn(true);

            assertThatThrownBy(() -> service.create(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(scheduleRepo, never()).save(any());
        }

        @Test
        void whenLinkedRequestBelongsToDifferentStaff_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(scheduleRepo.existsPendingForStaff(STAFF_ID)).thenReturn(false);
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(StaffMember.builder().staffId(999).build())
                .status(HrStatus.SKILL_REQ_PENDING).build();
            when(skillRequestService.getActive(1L)).thenReturn(linked);

            CreateEvaluationScheduleRequest req = validReq();
            req.setSkillRequestId(1L);

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenLinkedRequestAlreadyCancelled_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(scheduleRepo.existsPendingForStaff(STAFF_ID)).thenReturn(false);
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(memberOfMyTeam())
                .status(HrStatus.SKILL_REQ_CANCELLED).build();
            when(skillRequestService.getActive(1L)).thenReturn(linked);

            CreateEvaluationScheduleRequest req = validReq();
            req.setSkillRequestId(1L);

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenValidWithLinkedRequest_setsRequestToScheduled() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(scheduleRepo.existsPendingForStaff(STAFF_ID)).thenReturn(false);
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(memberOfMyTeam()).skillset(activeSkill())
                .status(HrStatus.SKILL_REQ_PENDING).build();
            when(skillRequestService.getActive(1L)).thenReturn(linked);
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateEvaluationScheduleRequest req = validReq();
            req.setSkillRequestId(1L);

            EvaluationScheduleDto dto = service.create(req);

            assertThat(linked.getStatus()).isEqualTo(HrStatus.SKILL_REQ_SCHEDULED);
            assertThat(dto.getStatus()).isEqualTo(HrStatus.SCHEDULE_PENDING);
        }

        @Test
        void whenValidWithoutLinkedRequest_createsDirectSchedule() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(memberOfMyTeam()));
            when(scheduleRepo.existsPendingForStaff(STAFF_ID)).thenReturn(false);
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));

            EvaluationScheduleDto dto = service.create(validReq());

            assertThat(dto.getSkillRequestId()).isNull();
            verify(skillRequestService, never()).getActive(any());
        }
    }

    @Nested
    class ListSchedules {

        @Test
        void tlScope_usesFindByTeamLead() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(scheduleRepo.findByTeamLead(TL_STAFF_ID)).thenReturn(Collections.emptyList());

            service.list("TL", null);

            verify(scheduleRepo).findByTeamLead(TL_STAFF_ID);
        }

        @Test
        void staffScope_usesFindByStaff() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            when(scheduleRepo.findByStaff(STAFF_ID)).thenReturn(Collections.emptyList());

            service.list("STAFF", null);

            verify(scheduleRepo).findByStaff(STAFF_ID);
        }
    }

    @Nested
    class Respond {

        private EvaluationSchedule pendingScheduleForMe() {
            return EvaluationSchedule.builder()
                .scheduleId(1L).staff(StaffMember.builder().staffId(STAFF_ID).build())
                .teamLead(tl()).status(HrStatus.SCHEDULE_PENDING).build();
        }

        @Test
        void whenNotAddressedToMe_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(pendingScheduleForMe()));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("ACCEPT");

            assertThatThrownBy(() -> service.respond(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenAlreadyResponded_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            EvaluationSchedule s = pendingScheduleForMe();
            s.setStatus(HrStatus.SCHEDULE_ACCEPTED);
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("ACCEPT");

            assertThatThrownBy(() -> service.respond(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenAccept_setsAcceptedStatus() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(pendingScheduleForMe()));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("accept"); // chữ thường

            EvaluationScheduleDto dto = service.respond(1L, req);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.SCHEDULE_ACCEPTED);
        }

        @Test
        void whenDeclineBelowThreshold_returnsLinkedRequestToPending() {
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).skillset(activeSkill()).status(HrStatus.SKILL_REQ_SCHEDULED).build();
            EvaluationSchedule s = pendingScheduleForMe();
            s.setSkillRequest(linked);
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
            // Chỉ 1 lần từ chối trước đó (dưới ngưỡng 5) trong toàn bộ lịch sử.
            when(scheduleRepo.findAll()).thenReturn(List.of(s));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("DECLINE");
            req.setReason("Bận việc cá nhân");

            service.respond(1L, req);

            assertThat(linked.getStatus()).isEqualTo(HrStatus.SKILL_REQ_PENDING);
        }

        @Test
        void whenDeclineReachesThreshold_autoCancelsLinkedRequest() {
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).skillset(activeSkill()).status(HrStatus.SKILL_REQ_SCHEDULED).build();
            EvaluationSchedule s = pendingScheduleForMe();
            s.setSkillRequest(linked);
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));

            // Giả lập đã có đủ 5 lịch DECLINED trước đó cho CÙNG yêu cầu (bao gồm
            // chính lịch vừa lưu ở trên, đã đổi status DECLINED trước khi đếm).
            List<EvaluationSchedule> history = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                history.add(EvaluationSchedule.builder()
                    .scheduleId((long) (100 + i)).skillRequest(linked)
                    .status(HrStatus.SCHEDULE_DECLINED).deleted(false).build());
            }
            when(scheduleRepo.findAll()).thenReturn(history);
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("DECLINE");
            req.setReason("Không sắp xếp được thời gian");

            service.respond(1L, req);

            assertThat(linked.getStatus()).isEqualTo(HrStatus.SKILL_REQ_CANCELLED);
        }

        @Test
        void whenDeclineButNoLinkedRequest_doesNotTouchRequestRepo() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(STAFF_ID).build());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(pendingScheduleForMe()));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));

            RespondScheduleRequest req = new RespondScheduleRequest();
            req.setDecision("DECLINE");
            req.setReason("Bận");

            service.respond(1L, req);

            verify(requestRepo, never()).save(any());
            verify(scheduleRepo, never()).findAll();
        }
    }

    @Nested
    class Withdraw {

        @Test
        void whenNotSender_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            EvaluationSchedule s = EvaluationSchedule.builder()
                .scheduleId(1L).teamLead(tl()).status(HrStatus.SCHEDULE_PENDING).build();
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));

            assertThatThrownBy(() -> service.withdraw(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenNotPending_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tl());
            EvaluationSchedule s = EvaluationSchedule.builder()
                .scheduleId(1L).teamLead(tl()).status(HrStatus.SCHEDULE_ACCEPTED).build();
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));

            assertThatThrownBy(() -> service.withdraw(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenValid_setsCancelledAndRestoresLinkedRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).skillset(activeSkill()).status(HrStatus.SKILL_REQ_SCHEDULED).build();
            EvaluationSchedule s = EvaluationSchedule.builder()
                .scheduleId(1L).teamLead(tl())
                .staff(StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build())
                .status(HrStatus.SCHEDULE_PENDING)
                .skillRequest(linked).build();
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            EvaluationScheduleDto dto = service.withdraw(1L);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.SCHEDULE_CANCELLED);
            assertThat(linked.getStatus()).isEqualTo(HrStatus.SKILL_REQ_PENDING);
        }
    }

    @Nested
    class RecordResult {

        private EvaluationSchedule acceptedScheduleByMe() {
            return EvaluationSchedule.builder()
                .scheduleId(1L).teamLead(tl())
                .staff(StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build())
                .status(HrStatus.SCHEDULE_ACCEPTED).build();
        }

        @Test
        void whenStaffNotYetAccepted_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tl());
            EvaluationSchedule s = acceptedScheduleByMe();
            s.setStatus(HrStatus.SCHEDULE_PENDING);
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(2);

            assertThatThrownBy(() -> service.recordResult(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenAssessedLevelInvalid_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(acceptedScheduleByMe()));
            when(jobLevelRepo.findById(99)).thenReturn(Optional.empty());

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(99);

            assertThatThrownBy(() -> service.recordResult(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenDirectScheduleWithoutSkillsetId_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(acceptedScheduleByMe())); // skillRequest null
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(2);
            req.setSkillsetId(null);

            assertThatThrownBy(() -> service.recordResult(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenResultAlreadyRecorded_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tl());
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).assessedAt(OffsetDateTime.now().minusDays(1)).build();
            EvaluationSchedule s = acceptedScheduleByMe();
            s.setSkillRequest(linked);
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(2);

            assertThatThrownBy(() -> service.recordResult(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenValidWithLinkedRequest_recordsResultAndCompletesSchedule() {
            when(currentUser.getStaff()).thenReturn(tl());
            SkillUpdateRequest linked = SkillUpdateRequest.builder()
                .skillRequestId(1L).assessedAt(null).build();
            EvaluationSchedule s = acceptedScheduleByMe();
            s.setSkillRequest(linked);
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(s));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
            when(skillRequestService.toDto(linked)).thenReturn(SkillRequestDto.builder().id(1L).build());

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(2);
            req.setRecommendation("UPGRADE");
            req.setComments("Nắm vững kiến thức");

            service.recordResult(1L, req);

            assertThat(linked.getStatus()).isEqualTo(HrStatus.SKILL_REQ_REVIEWED);
            assertThat(s.getStatus()).isEqualTo(HrStatus.SCHEDULE_COMPLETED);
        }

        @Test
        void whenDirectScheduleWithValidSkillset_createsNewSkillRequest() {
            when(currentUser.getStaff()).thenReturn(tl());
            when(scheduleRepo.findById(1L)).thenReturn(Optional.of(acceptedScheduleByMe()));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));
            when(scheduleRepo.save(any(EvaluationSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
            when(skillRequestService.toDto(any())).thenReturn(SkillRequestDto.builder().id(1L).build());

            TlEvaluationRequest req = new TlEvaluationRequest();
            req.setAssessedLevelId(2);
            req.setSkillsetId(1);
            req.setRecommendation("MAINTAIN");

            service.recordResult(1L, req);

            verify(requestRepo).save(any(SkillUpdateRequest.class));
        }
    }
}
