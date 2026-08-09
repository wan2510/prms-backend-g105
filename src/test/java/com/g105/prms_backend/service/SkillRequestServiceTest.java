package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.skill.CreateSkillRequestRequest;
import com.g105.prms_backend.model.dto.skill.HrSkillDecisionRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link SkillRequestService}. Lưu ý riêng của module này:
 * {@code HrStatus.SKILL_REQ_SCHEDULED} và {@code SKILL_REQ_REVIEWED} CÙNG là
 * chuỗi {@code "TESTING"} (trùng giá trị, khác hằng số) — và trạng thái duyệt/
 * từ chối lưu DB là {@code "PASSED"}/{@code "NOT_PASSED"}, không phải
 * {@code "APPROVED"}/{@code "REJECTED"} — cùng kiểu bẫy đặt tên đã gặp ở
 * LeaveRequestService ("ACCEPTED" thay vì "APPROVED"), nên test khoá chặt lại.
 *
 * <p>ĐÃ SỬA (xem chi tiết tại từng test):
 * <ul>
 *   <li>{@code Cancel.whenPending_setsCancelledStatus}: thiếu {@code .skillset(...)}
 *       khi build request khiến {@code toDto()} NPE trên {@code r.getSkillset()}.</li>
 *   <li>{@code Decide.whenApprove_addsSkillToStaffSkillSet}: gọi {@code activeSkill()}
 *       hai lần tạo hai instance khác nhau, {@code contains()} so sánh theo reference
 *       nên luôn fail dù service hoạt động đúng.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class SkillRequestServiceTest {

    @Mock private SkillUpdateRequestRepository requestRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private SkillRequestService service;

    private static final Integer STAFF_ID = 10;

    @BeforeEach
    void setUp() {
        service = new SkillRequestService(requestRepo, skillsetRepo, jobLevelRepo, staffRepo, currentUser, audit);
    }

    private StaffMember staff() {
        return StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Staff").build();
    }

    private Skillset activeSkill() {
        return Skillset.builder().skillsetId(1).name("Java").active(true).build();
    }

    private JobLevel activeLevel() {
        return JobLevel.builder().jobLevelId(2).name("Senior").active(true).build();
    }

    private CreateSkillRequestRequest validCreateReq() {
        CreateSkillRequestRequest req = new CreateSkillRequestRequest();
        req.setSkillsetId(1);
        req.setRequestedLevelId(2);
        req.setJustification("Đã làm dự án lớn");
        return req;
    }

    @Nested
    class Create {

        @Test
        void whenSkillNotFound_throwsNotFound() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(skillsetRepo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenSkillInactive_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(staff());
            Skillset inactive = Skillset.builder().skillsetId(1).active(false).build();
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(inactive));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenRequestedLevelIdNull_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));

            CreateSkillRequestRequest req = validCreateReq();
            req.setRequestedLevelId(null);

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenLevelInactive_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(
                JobLevel.builder().jobLevelId(2).active(false).build()));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenOpenRequestAlreadyExistsForSkill_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(requestRepo.existsOpenForStaffAndSkill(STAFF_ID, 1)).thenReturn(true);

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(requestRepo, never()).save(any());
        }

        @Test
        void whenValid_savesWithPendingStatus() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(requestRepo.existsOpenForStaffAndSkill(STAFF_ID, 1)).thenReturn(false);
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            SkillRequestDto dto = service.create(validCreateReq());

            assertThat(dto.getStatus()).isEqualTo(HrStatus.SKILL_REQ_PENDING);
        }
    }

    @Nested
    class Update {

        private SkillUpdateRequest existing(String status) {
            return SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff()).skillset(activeSkill())
                .status(status).deleted(false)
                .build();
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.SKILL_REQ_PENDING)));

            assertThatThrownBy(() -> service.update(1L, validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenStatusIsTesting_throwsConflict() {
            // SKILL_REQ_SCHEDULED == "TESTING" -> đã lên lịch thì khoá sửa.
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.SKILL_REQ_SCHEDULED)));

            assertThatThrownBy(() -> service.update(1L, validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenChangingToSameSkill_skipsDuplicateCheck() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.SKILL_REQ_PENDING)));
            when(skillsetRepo.findById(1)).thenReturn(Optional.of(activeSkill()));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            // req.skillsetId == existing.skillset.skillsetId (cùng là 1) -> không gọi existsOpenForStaffAndSkill.
            service.update(1L, validCreateReq());

            verify(requestRepo, never()).existsOpenForStaffAndSkill(any(), any());
        }

        @Test
        void whenChangingToDifferentSkillAlreadyOpen_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(existing(HrStatus.SKILL_REQ_PENDING)));
            Skillset otherSkill = Skillset.builder().skillsetId(2).active(true).build();
            when(skillsetRepo.findById(2)).thenReturn(Optional.of(otherSkill));
            when(jobLevelRepo.findById(2)).thenReturn(Optional.of(activeLevel()));
            when(requestRepo.existsOpenForStaffAndSkill(STAFF_ID, 2)).thenReturn(true);

            CreateSkillRequestRequest req = validCreateReq();
            req.setSkillsetId(2);

            assertThatThrownBy(() -> service.update(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }
    }

    @Nested
    class Cancel {

        @Test
        void whenPending_setsCancelledStatus() {
            // BUG CŨ: thiếu .skillset(...) -> toDto() gọi r.getSkillset().getSkillsetId()
            // trên null làm cancel() NPE trước khi kịp trả về DTO.
            SkillUpdateRequest r = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff()).skillset(activeSkill())
                .status(HrStatus.SKILL_REQ_PENDING).build();
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(r));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            SkillRequestDto dto = service.cancel(1L);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.SKILL_REQ_CANCELLED);
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            SkillUpdateRequest r = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff()).status(HrStatus.SKILL_REQ_PENDING).build();
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(requestRepo.findById(1L)).thenReturn(Optional.of(r));

            assertThatThrownBy(() -> service.cancel(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Nested
    class ListAndDetail {

        @Test
        void list_hrScope_usesFindAllActive() {
            when(requestRepo.findAllActive()).thenReturn(List.of());

            service.list("HR", null, null);

            verify(requestRepo).findAllActive();
        }

        @Test
        void list_tlScope_usesFindByTeamLeadOfCurrentUser() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findByTeamLead(STAFF_ID)).thenReturn(List.of());

            service.list("TL", null, null);

            verify(requestRepo).findByTeamLead(STAFF_ID);
        }

        @Test
        void list_defaultScope_usesFindByStaffOfCurrentUser() {
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.findByStaff(STAFF_ID)).thenReturn(List.of());

            service.list("STAFF", null, null);

            verify(requestRepo).findByStaff(STAFF_ID);
        }

        @Test
        void list_filtersByStaffId() {
            when(requestRepo.findAllActive()).thenReturn(List.of(
                SkillUpdateRequest.builder().skillRequestId(1L).staff(staff())
                    .skillset(activeSkill()).status("PENDING").build(),
                SkillUpdateRequest.builder().skillRequestId(2L)
                    .staff(StaffMember.builder().staffId(999).build())
                    .skillset(activeSkill()).status("PENDING").build()));

            List<SkillRequestDto> result = service.list("HR", null, STAFF_ID);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(1L);
        }

        @Test
        void detail_whenNotFound_throwsNotFound() {
            when(requestRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.detail(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class Decide {

        private SkillUpdateRequest pendingRequest() {
            return SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff()).skillset(activeSkill())
                .status(HrStatus.SKILL_REQ_PENDING).build();
        }

        @Test
        void whenTestingWithoutAssessment_throwsConflict() {
            // TESTING nhưng chưa có assessedAt -> chưa quyết được.
            SkillUpdateRequest r = pendingRequest();
            r.setStatus(HrStatus.SKILL_REQ_SCHEDULED);
            r.setAssessedAt(null);
            when(requestRepo.findById(1L)).thenReturn(Optional.of(r));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenApprove_setsPassedStatusNotApprovedString() {
            // Điểm mấu chốt: DB dùng "PASSED", không phải "APPROVED".
            when(requestRepo.findById(1L)).thenReturn(Optional.of(pendingRequest()));
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(staff()));
            when(currentUser.getStaff()).thenReturn(staff());
            when(currentUser.getAccount()).thenReturn(null);
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("approve"); // chữ thường -> service tự uppercase khi so sánh

            SkillRequestDto dto = service.decide(1L, req);

            assertThat(dto.getStatus())
                .isEqualTo("PASSED")
                .isEqualTo(HrStatus.SKILL_REQ_COMPLETED)
                .isNotEqualTo("APPROVED");
        }

        @Test
        void whenApprove_addsSkillToStaffSkillSet() {
            // BUG CŨ: assert dùng activeSkill() gọi LẦN 2 -> tạo instance khác với
            // instance đã gắn vào request (activeSkill() lần 1 bên trong pendingRequest()).
            // Skillset không override equals()/hashCode() theo id nên .contains() so
            // sánh theo reference và luôn fail dù service add đúng skill vào staff.
            // Fix: giữ đúng MỘT instance skill dùng chung cho cả setup lẫn assert.
            Skillset skill = activeSkill();
            SkillUpdateRequest request = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff()).skillset(skill)
                .status(HrStatus.SKILL_REQ_PENDING).build();
            StaffMember s = staff();
            when(requestRepo.findById(1L)).thenReturn(Optional.of(request));
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(s));
            when(currentUser.getStaff()).thenReturn(staff());
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE");

            service.decide(1L, req);

            assertThat(s.getSkills()).contains(skill);
        }

        @Test
        void whenApproveWithExplicitNewLevel_appliesThatLevel() {
            when(requestRepo.findById(1L)).thenReturn(Optional.of(pendingRequest()));
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(staff()));
            when(currentUser.getStaff()).thenReturn(staff());
            when(jobLevelRepo.findById(3)).thenReturn(Optional.of(
                JobLevel.builder().jobLevelId(3).name("Lead").active(true).build()));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE");
            req.setNewLevelId(3);

            service.decide(1L, req);

            verify(jobLevelRepo).findById(3);
        }

        @Test
        void whenApproveWithoutExplicitLevelButRecommendationUpgrade_appliesAssessedLevel() {
            SkillUpdateRequest r = pendingRequest();
            r.setAssessedLevel(JobLevel.builder().jobLevelId(5).name("Principal").active(true).build());
            r.setRecommendation("UPGRADE");
            when(requestRepo.findById(1L)).thenReturn(Optional.of(r));
            StaffMember s = staff();
            when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(s));
            when(currentUser.getStaff()).thenReturn(staff());
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE"); // không set newLevelId

            service.decide(1L, req);

            assertThat(s.getJobLevel().getJobLevelId()).isEqualTo(5);
            verify(jobLevelRepo, never()).findById(any());
        }

        @Test
        void whenReject_setsNotPassedAndDoesNotTouchStaff() {
            when(requestRepo.findById(1L)).thenReturn(Optional.of(pendingRequest()));
            when(currentUser.getStaff()).thenReturn(staff());
            when(requestRepo.save(any(SkillUpdateRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("REJECT");
            req.setHrComment("Chưa đủ minh chứng");

            SkillRequestDto dto = service.decide(1L, req);

            assertThat(dto.getStatus()).isEqualTo(HrStatus.SKILL_REQ_REJECTED).isEqualTo("NOT_PASSED");
            verify(staffRepo, never()).findById(any());
            verify(staffRepo, never()).save(any());
        }

        @Test
        void whenApproveButSkillNoLongerActive_throwsBadRequest() {
            SkillUpdateRequest r = SkillUpdateRequest.builder()
                .skillRequestId(1L).staff(staff())
                .skillset(Skillset.builder().skillsetId(1).active(false).build())
                .status(HrStatus.SKILL_REQ_PENDING).build();
            when(requestRepo.findById(1L)).thenReturn(Optional.of(r));

            HrSkillDecisionRequest req = new HrSkillDecisionRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(staffRepo, never()).save(any());
        }
    }
}
