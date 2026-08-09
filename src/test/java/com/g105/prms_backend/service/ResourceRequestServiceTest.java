package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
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
import com.g105.prms_backend.model.dto.resourcerequest.CreateResourceRequestRequest;
import com.g105.prms_backend.model.dto.resourcerequest.ResourceRequestDto;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link ResourceRequestService}. Cùng pattern
 * SecurityContextHolder trực tiếp như ConflictService/EscalationService.
 *
 * <p>Trọng tâm test: logic "gộp" (fold) nhiều field rời rạc của DTO vào 1 cột
 * {@code reason} duy nhất (do bảng hiring_request không có cột riêng), và
 * logic SUY LUẬN job position mờ (fuzzy match theo tên) khi FE không gửi
 * {@code jobPositionId} — đây là phần dễ vỡ nhất trong service vì phụ thuộc
 * vào nội dung chuỗi, không phải khoá ngoại tường minh.
 */
@ExtendWith(MockitoExtension.class)
class ResourceRequestServiceTest {

    @Mock private HiringRequestRepository hiringRequestRepo;
    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private UserAccountRepository userRepo;

    private ResourceRequestService service;

    private static final Integer RM_STAFF_ID = 1;
    private static final String USERNAME = "rm.user";

    @BeforeEach
    void setUp() {
        service = new ResourceRequestService(hiringRequestRepo, jobPositionRepo, userRepo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login() {
        StaffMember staff = StaffMember.builder().staffId(RM_STAFF_ID).fullName("RM Nguyen").build();
        UserAccount account = UserAccount.builder().userId(1).staff(staff).build();
        org.mockito.Mockito.lenient().when(userRepo.findByUsernameAndDeletedFalse(USERNAME))
            .thenReturn(Optional.of(account));

        Authentication auth = new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of());
        SecurityContext context = mock(SecurityContext.class);
        org.mockito.Mockito.lenient().when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
    }

    private JobPosition position(int id, String name) {
        return JobPosition.builder().jobPositionId(id).name(name).active(true).build();
    }

    private CreateResourceRequestRequest baseReq() {
        CreateResourceRequestRequest req = new CreateResourceRequestRequest();
        req.setTitle("Cần Backend Dev");
        req.setHeadcount(2);
        req.setJustification("Dự án mới thiếu người");
        req.setPriority("high");
        return req;
    }

    @Nested
    class CreateRequest {

        @Test
        void whenJobPositionIdProvided_usesItDirectly() {
            login();
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "Backend Developer")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getJobPositionName()).isEqualTo("Backend Developer");
            verify(jobPositionRepo, never()).findByActiveTrueOrderByName();
        }

        @Test
        void whenJobPositionIdInvalid_throwsNotFound() {
            login();
            when(jobPositionRepo.findById(999)).thenReturn(Optional.empty());

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(999);

            assertThatThrownBy(() -> service.createRequest(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenNoJobPositionIdButSkillNameMatches_fuzzyMatchesByName() {
            login();
            when(jobPositionRepo.findByActiveTrueOrderByName()).thenReturn(List.of(
                position(1, "Frontend Developer"),
                position(2, "Backend Developer"),
                position(3, "QA Tester")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            CreateResourceRequestRequest.SkillRequestDto skill = new CreateResourceRequestRequest.SkillRequestDto();
            skill.setSkillName("Backend");
            req.setSkills(List.of(skill));

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getJobPositionName()).isEqualTo("Backend Developer");
        }

        @Test
        void whenNoMatchFound_fallsBackToFirstActivePosition() {
            login();
            when(jobPositionRepo.findByActiveTrueOrderByName()).thenReturn(List.of(
                position(1, "Frontend Developer"),
                position(2, "QA Tester")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setTitle("Không khớp gì cả xyz123");

            ResourceRequestDto dto = service.createRequest(req);

            // Không khớp tên nào -> rơi về phần tử đầu tiên trong danh sách active.
            assertThat(dto.getJobPositionName()).isEqualTo("Frontend Developer");
        }

        @Test
        void whenNoActivePositionsExistAtAll_throwsConflict() {
            login();
            when(jobPositionRepo.findByActiveTrueOrderByName()).thenReturn(List.of());

            assertThatThrownBy(() -> service.createRequest(baseReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenHeadcountZeroOrNegative_clampedToOne() {
            login();
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "Backend Developer")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);
            req.setHeadcount(0);

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getQuantity()).isEqualTo(1);
        }

        @Test
        void foldsAllFieldsIntoReasonString() {
            login();
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "Backend Developer")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);
            req.setNeededBy(LocalDate.of(2026, 3, 1));

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getReason())
                .contains("Cần Backend Dev")
                .contains("Ưu tiên: HIGH") // priority tự viết hoa
                .contains("2026-03-01")
                .contains("Dự án mới thiếu người");
        }

        @Test
        void whenPriorityMissing_defaultsToMedium() {
            login();
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "Backend Developer")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);
            req.setPriority(null);

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getReason()).contains("Ưu tiên: MEDIUM");
        }

        @Test
        void savesWithPendingStatus() {
            login();
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "Backend Developer")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);

            ResourceRequestDto dto = service.createRequest(req);

            assertThat(dto.getStatus()).isEqualTo("PENDING");
        }
    }

    @Nested
    class UpdateRequest {

        private HiringRequest pendingOwnedByRm() {
            return HiringRequest.builder()
                .hiringRequestId(1L)
                .requestedByRm(StaffMember.builder().staffId(RM_STAFF_ID).build())
                .jobPosition(position(1, "Old Position"))
                .status("PENDING")
                .build();
        }

        @Test
        void whenNotFound_throwsNotFound() {
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateRequest(1L, baseReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenNotPending_throwsConflict() {
            HiringRequest hr = pendingOwnedByRm();
            hr.setStatus("APPROVED");
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            assertThatThrownBy(() -> service.updateRequest(1L, baseReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenNotOwner_throwsForbidden() {
            login();
            HiringRequest hr = pendingOwnedByRm();
            hr.setRequestedByRm(StaffMember.builder().staffId(999).build());
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            assertThatThrownBy(() -> service.updateRequest(1L, baseReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenValid_updatesFields() {
            login();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(pendingOwnedByRm()));
            when(jobPositionRepo.findById(5)).thenReturn(Optional.of(position(5, "New Position")));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateResourceRequestRequest req = baseReq();
            req.setJobPositionId(5);

            ResourceRequestDto dto = service.updateRequest(1L, req);

            assertThat(dto.getJobPositionName()).isEqualTo("New Position");
        }
    }

    @Nested
    class GetRequests {

        @Test
        void whenStatusNullOrBlank_usesFindAll() {
            when(hiringRequestRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

            service.getRequests(null);

            verify(hiringRequestRepo).findAllByOrderByCreatedAtDesc();
        }

        @Test
        void whenStatusIsAll_usesFindAll() {
            // "ALL" là giá trị đặc biệt của FE, không phải trạng thái thật trong DB.
            when(hiringRequestRepo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

            service.getRequests("ALL");

            verify(hiringRequestRepo).findAllByOrderByCreatedAtDesc();
            verify(hiringRequestRepo, never()).findByStatusIgnoreCaseOrderByCreatedAtDesc(any());
        }

        @Test
        void whenStatusProvided_filtersByStatus() {
            when(hiringRequestRepo.findByStatusIgnoreCaseOrderByCreatedAtDesc("PENDING")).thenReturn(List.of());

            service.getRequests("PENDING");

            verify(hiringRequestRepo).findByStatusIgnoreCaseOrderByCreatedAtDesc("PENDING");
        }
    }

    @Nested
    class SubmitRequest {

        @Test
        void whenExists_doesNothingSuccessfully() {
            when(hiringRequestRepo.existsById(1L)).thenReturn(true);

            service.submitRequest(1L);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenNotExists_throwsNotFound() {
            when(hiringRequestRepo.existsById(1L)).thenReturn(false);

            assertThatThrownBy(() -> service.submitRequest(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class RecallRequest {

        @Test
        void whenPending_setsCancelledStatus() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("PENDING").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));
            when(hiringRequestRepo.save(any(HiringRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            service.recallRequest(1L);

            assertThat(hr.getStatus()).isEqualTo("CANCELLED");
        }

        @Test
        void whenNotPending_throwsConflict() {
            HiringRequest hr = HiringRequest.builder().hiringRequestId(1L).status("APPROVED").build();
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.of(hr));

            assertThatThrownBy(() -> service.recallRequest(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(hiringRequestRepo, never()).save(any());
        }

        @Test
        void whenNotFound_throwsNotFound() {
            when(hiringRequestRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.recallRequest(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
