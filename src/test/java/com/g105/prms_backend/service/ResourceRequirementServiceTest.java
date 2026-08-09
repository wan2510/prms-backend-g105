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
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.dto.requirement.HiringDecisionRequest;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.dto.requirement.HrStatusUpdateRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.SkillsetRepository;

/**
 * Unit test cho {@link ResourceRequirementService} — luồng tuyển dụng "đầy đủ"
 * (RM tạo → Director duyệt ngân sách → HR chốt kết quả), khác với
 * {@code ResourceRequestService} là biến thể "nhẹ" không có 2 bước sau.
 *
 * <p>PHÁT HIỆN đáng chú ý: {@code HrStatusUpdateRequest} validate ở tầng DTO
 * cho phép {@code FULFILLED|CANCELLED} (@Pattern), nhưng service
 * {@code updateHrStatus()} thực tế CHỈ chấp nhận {@code "FULFILLED"} — gửi
 * {@code "CANCELLED"} sẽ qua được validate rồi mới bị service chặn 400. Test
 * khoá lại đúng hành vi thực tế này.
 */
@ExtendWith(MockitoExtension.class)
class ResourceRequirementServiceTest {

    @Mock private HiringRequestRepository hiringRequestRepo;
    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService auditService;

    private ResourceRequirementService service;

    private static final Integer RM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new ResourceRequirementService(
            hiringRequestRepo, jobPositionRepo, jobLevelRepo, skillsetRepo, currentUser, auditService);
    }

    private StaffMember rm() {
        return StaffMember.builder().staffId(RM_STAFF_ID).fullName("RM Nguyen").build();
    }

    private JobPosition position() {
        return JobPosition.builder().jobPositionId(5).name("Backend Developer").active(true).build();
    }

    private Skillset javaSkill() {
        return Skillset.builder().skillsetId(1).name("Java").active(true).build();
    }

    private CreateResourceRequirementRequest validReq() {
        CreateResourceRequirementRequest req = new CreateResourceRequirementRequest();
        req.setJobPositionId(5);
        req.setHeadcount(2);
        req.setJustification("Dự án mới cần bổ sung");
        var skill = new CreateResourceRequirementRequest.SkillRequestDto();
        skill.setSkillName("Java");
        req.setSkills(List.of(skill));
        return req;
    }

    @Nested
    class CreateRequirement {

        @Test
        void whenJobPositionNotFound_throwsNotFound() {
            when(jobPositionRepo.findById(5)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createRequirement(validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenSkillNameNotInActiveDictionary_throwsNotFound() {
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(javaSkill()));

            CreateResourceRequirementRequest req = validReq();
            req.getSkills().get(0).setSkillName("Kỹ Năng Không Tồn Tại");

            assertThatThrownBy(() -> service.createRequirement(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void skillNameMatchIsCaseInsensitiveAndTrimmed() {
            Skillset java = javaSkill(); // dùng chung 1 instance - Skillset không có equals()
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(java));
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.existsPendingForRmAndPosition(RM_STAFF_ID, 5)).thenReturn(false);
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequirementRequest req = validReq();
            req.getSkills().get(0).setSkillName("  jaVA  "); // khác hoa/thường + có khoảng trắng thừa

            HiringRequest hr = service.createRequirement(req);

            assertThat(hr.getRequiredSkills()).contains(java);
        }

        @Test
        void whenDuplicatePendingForSamePositionAndNotConfirmed_throwsConflict() {
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(javaSkill()));
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.existsPendingForRmAndPosition(RM_STAFF_ID, 5)).thenReturn(true);

            CreateResourceRequirementRequest req = validReq();
            req.setConfirmDuplicate(false);

            assertThatThrownBy(() -> service.createRequirement(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenDuplicateButConfirmed_savesAnyway() {
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(javaSkill()));
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequirementRequest req = validReq();
            req.setConfirmDuplicate(true);

            HiringRequest hr = service.createRequirement(req);

            assertThat(hr.getStatus()).isEqualTo("PENDING");
            // confirmDuplicate=true -> KHÔNG kiểm tra trùng nữa.
            verify(hiringRequestRepo, never()).existsPendingForRmAndPosition(any(), any());
        }

        @Test
        void whenJobLevelIdProvidedButInvalid_throwsNotFound() {
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(javaSkill()));
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.existsPendingForRmAndPosition(RM_STAFF_ID, 5)).thenReturn(false);
            when(jobLevelRepo.findById(9)).thenReturn(Optional.empty());

            CreateResourceRequirementRequest req = validReq();
            req.setJobLevelId(9);

            assertThatThrownBy(() -> service.createRequirement(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class UpdateRequirement {

        private HiringRequest pendingOwnedByRm() {
            return HiringRequest.builder()
                .hiringRequestId(1L).requestedByRm(rm())
                .jobPosition(position()).status("PENDING")
                .build();
        }

        @Test
        void whenNotPending_throwsConflict() {
            HiringRequest hr = pendingOwnedByRm();
            hr.setStatus("APPROVED");
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            assertThatThrownBy(() -> service.updateRequirement(1L, validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenStatusNull_treatedAsNotPending() {
            // hr.getStatus() null -> ternary trả "" -> không khớp PENDING -> CONFLICT,
            // không NPE.
            HiringRequest hr = pendingOwnedByRm();
            hr.setStatus(null);
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            assertThatThrownBy(() -> service.updateRequirement(1L, validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(pendingOwnedByRm()));

            assertThatThrownBy(() -> service.updateRequirement(1L, validReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenValid_doesNotCheckDuplicateEvenIfExists() {
            // Đang sửa chính phiếu đang PENDING -> không được tự chặn chính mình.
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(pendingOwnedByRm()));
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position()));
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(javaSkill()));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            service.updateRequirement(1L, validReq());

            verify(hiringRequestRepo, never()).existsPendingForRmAndPosition(any(), any());
        }
    }

    @Nested
    class SubmitAndRecall {

        @Test
        void submit_whenNotExists_throwsNotFound() {
            when(hiringRequestRepo.existsById(1L)).thenReturn(false);

            assertThatThrownBy(() -> service.submitRequirement(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void recall_setsCancelledRegardlessOfCurrentStatus() {
            // Khác ResourceRequestService.recallRequest(): bản này KHÔNG kiểm tra
            // trạng thái hiện tại trước khi huỷ.
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("APPROVED").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            service.recallRequirement(1L);

            assertThat(hr.getStatus()).isEqualTo("CANCELLED");
        }
    }

    @Nested
    class ListingAndDecide {

        @Test
        void listFor_rmScope_usesFindByRequestedByRm() {
            when(currentUser.getStaff()).thenReturn(rm());
            when(hiringRequestRepo.findByRequestedByRm_StaffIdOrderByCreatedAtDesc(RM_STAFF_ID))
                .thenReturn(List.of());

            service.listFor(true, null);

            verify(hiringRequestRepo).findByRequestedByRm_StaffIdOrderByCreatedAtDesc(RM_STAFF_ID);
        }

        @Test
        void listFor_directorHrScope_usesFindAll() {
            when(hiringRequestRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

            service.listFor(false, null);

            verify(hiringRequestRepo).findAllByOrderByCreatedAtDesc();
        }

        @Test
        void decide_whenNotPending_throwsConflict() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("APPROVED").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            HiringDecisionRequest req = new HiringDecisionRequest();
            req.setDecision("REJECTED");

            assertThatThrownBy(() -> service.decide(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void decide_whenValid_setsStatusAndApprovedByDirector() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("PENDING").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(7).fullName("Director A").build());
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HiringDecisionRequest req = new HiringDecisionRequest();
            req.setDecision("APPROVED");
            req.setReason("Ngân sách đủ");

            HiringRequestDto dto = service.decide(1L, req);

            assertThat(dto.getStatus()).isEqualTo("APPROVED");
            assertThat(dto.getApprovedByDirectorName()).isEqualTo("Director A");
        }
    }

    @Nested
    class UpdateHrStatus {

        @Test
        void whenNotApproved_throwsConflict() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("PENDING").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            HrStatusUpdateRequest req = new HrStatusUpdateRequest();
            req.setStatus("FULFILLED");

            assertThatThrownBy(() -> service.updateHrStatus(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenApprovedButTargetIsCancelled_throwsBadRequest() {
            // Trọng tâm: "CANCELLED" qua được @Pattern ở DTO nhưng service chặn.
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("APPROVED").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            HrStatusUpdateRequest req = new HrStatusUpdateRequest();
            req.setStatus("CANCELLED");

            assertThatThrownBy(() -> service.updateHrStatus(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenApprovedAndFulfilled_setsFulfilledStatus() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("APPROVED").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            HrStatusUpdateRequest req = new HrStatusUpdateRequest();
            req.setStatus("fulfilled"); // chữ thường -> service tự uppercase khi so sánh

            HiringRequestDto dto = service.updateHrStatus(1L, req);

            assertThat(dto.getStatus()).isEqualTo("FULFILLED");
        }
    }
}
