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
import com.g105.prms_backend.model.dto.escalation.CreateEscalationRequest;
import com.g105.prms_backend.model.dto.escalation.DirectorDecisionRequest;
import com.g105.prms_backend.model.dto.escalation.EscalationDto;
import com.g105.prms_backend.model.dto.escalation.ImplementRequest;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link EscalationService}. Giống ConflictService (không phải
 * CurrentUserService), service này đọc thẳng SecurityContextHolder — nên
 * dùng lại đúng pattern {@code login()}/{@code tearDown()} đã áp dụng ở
 * ConflictServiceTest.
 *
 * <p>Lưu ý quan trọng đã ghi ở ConflictServiceTest: {@code ConflictCase.status}
 * ở service NÀY dùng PascalCase ("Escalated"/"Closed"), khác hẳn
 * ConflictService dùng UPPERCASE ("RAISING"/"CLOSED") — hai luồng không chia
 * sẻ chung 1 tập giá trị trên cùng field, test khoá lại đúng dạng PascalCase
 * cho service này.
 */
@ExtendWith(MockitoExtension.class)
class EscalationServiceTest {

    @Mock private EscalationCaseRepository escalationRepo;
    @Mock private ConflictCaseRepository conflictRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private AuditLogRepository auditLogRepo;

    private EscalationService service;

    private static final Integer STAFF_ID = 1;
    private static final String USERNAME = "rm.user";

    @BeforeEach
    void setUp() {
        service = new EscalationService(escalationRepo, conflictRepo, assignmentRepo, userRepo, auditLogRepo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Đăng nhập giả, gắn StaffMember tương ứng trong userRepo mock.
     *
     * <p>Cả 2 stub đều dùng {@code lenient()}: nhiều test ở đây throw sớm (case
     * not found, đã có quyết định, không phải chủ...) trước khi kịp chạm tới
     * {@code currentAccount()}/{@code currentStaff()} — tức trước khi đụng tới
     * SecurityContextHolder hay userRepo. Rút kinh nghiệm từ ConflictServiceTest
     * (ban đầu quên lenient, phải sửa lại sau khi chạy thật mới lộ ra).
     */
    private StaffMember login() {
        StaffMember staff = StaffMember.builder().staffId(STAFF_ID).fullName("RM Nguyen").build();
        UserAccount account = UserAccount.builder().userId(1).staff(staff).build();
        org.mockito.Mockito.lenient().when(userRepo.findByUsernameAndDeletedFalse(USERNAME))
            .thenReturn(Optional.of(account));

        Authentication auth = new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of());
        SecurityContext context = mock(SecurityContext.class);
        org.mockito.Mockito.lenient().when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
        return staff;
    }

    private ConflictCase conflictCase(String status) {
        StaffMember affected = StaffMember.builder().staffId(50).fullName("Nguyen Bi Anh Huong").build();
        return ConflictCase.builder()
            .conflictCaseId(100L).staff(affected).status(status)
            .description("Xung đột nghiêm trọng").build();
    }

    @Nested
    class Escalate {

        @Test
        void whenConflictCaseNotFound_throwsNotFound() {
            login();
            when(conflictRepo.findById(100L)).thenReturn(Optional.empty());

            CreateEscalationRequest req = new CreateEscalationRequest();
            req.setConflictCaseId(100L);
            req.setRecommendedOption("Giảm tải");
            req.setFinalAnalysis("Đã thử mọi phương án nội bộ");

            assertThatThrownBy(() -> service.escalate(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(escalationRepo, never()).save(any());
        }

        @Test
        void whenValid_setsConflictStatusToEscalatedPascalCase() {
            login();
            ConflictCase c = conflictCase("ANALYSING"); // chưa Escalated
            when(conflictRepo.findById(100L)).thenReturn(Optional.of(c));
            when(assignmentRepo.findActiveByStaff(50)).thenReturn(Collections.emptyList());
            when(escalationRepo.save(any(EscalationCase.class))).thenAnswer(inv -> {
                EscalationCase e = inv.getArgument(0);
                e.setEscalationCaseId(1L);
                return e;
            });

            CreateEscalationRequest req = new CreateEscalationRequest();
            req.setConflictCaseId(100L);
            req.setRecommendedOption("Giảm tải");
            req.setFinalAnalysis("Đã thử mọi phương án nội bộ");

            EscalationDto dto = service.escalate(req);

            assertThat(c.getStatus())
                .as("Phải PascalCase \"Escalated\", không phải UPPERCASE kiểu ConflictService")
                .isEqualTo("Escalated")
                .isNotEqualTo("RAISING");
            assertThat(dto.getStatus()).isEqualTo("PENDING");
            verify(conflictRepo).save(c);
        }

        @Test
        void whenConflictAlreadyEscalated_doesNotResaveConflict() {
            login();
            ConflictCase c = conflictCase("Escalated"); // đã đúng trạng thái từ trước
            when(conflictRepo.findById(100L)).thenReturn(Optional.of(c));
            when(assignmentRepo.findActiveByStaff(50)).thenReturn(Collections.emptyList());
            when(escalationRepo.save(any(EscalationCase.class))).thenAnswer(inv -> inv.getArgument(0));

            CreateEscalationRequest req = new CreateEscalationRequest();
            req.setConflictCaseId(100L);
            req.setRecommendedOption("Giảm tải");
            req.setFinalAnalysis("Đã thử mọi phương án nội bộ");

            service.escalate(req);

            verify(conflictRepo, never()).save(any());
        }
    }

    @Nested
    class Update {

        private EscalationCase pendingOwnedBy(StaffMember rm) {
            return EscalationCase.builder()
                .escalationCaseId(1L)
                .conflictCase(conflictCase("Escalated"))
                .createdByRm(rm)
                .directorDecision(null)
                .build();
        }

        private CreateEscalationRequest req() {
            CreateEscalationRequest req = new CreateEscalationRequest();
            req.setConflictCaseId(100L);
            req.setRecommendedOption("Phương án mới");
            req.setFinalAnalysis("Phân tích cập nhật");
            return req;
        }

        @Test
        void whenDirectorAlreadyDecided_throwsConflict() {
            EscalationCase e = pendingOwnedBy(StaffMember.builder().staffId(STAFF_ID).build());
            e.setDirectorDecision("Đồng ý phương án");
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(e));

            assertThatThrownBy(() -> service.update(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(escalationRepo, never()).save(any());
        }

        @Test
        void whenNotOwnRm_throwsForbidden() {
            login();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(
                pendingOwnedBy(StaffMember.builder().staffId(999).build())));

            assertThatThrownBy(() -> service.update(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenTryingToChangeConflictCase_throwsBadRequest() {
            login();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(
                pendingOwnedBy(StaffMember.builder().staffId(STAFF_ID).build())));

            CreateEscalationRequest req = req();
            req.setConflictCaseId(999L); // khác với conflictCaseId gốc (100L)

            assertThatThrownBy(() -> service.update(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenValid_updatesAnalysisAndOption() {
            login();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(
                pendingOwnedBy(StaffMember.builder().staffId(STAFF_ID).build())));
            when(escalationRepo.save(any(EscalationCase.class))).thenAnswer(inv -> inv.getArgument(0));

            EscalationDto dto = service.update(1L, req());

            assertThat(dto.getRecommendedOption()).isEqualTo("Phương án mới");
            assertThat(dto.getFinalAnalysis()).isEqualTo("Phân tích cập nhật");
        }
    }

    @Nested
    class ListAndDetail {

        @Test
        void list_whenStatusBlank_usesFindAll() {
            when(escalationRepo.findAllByOrderByCreatedAtDesc()).thenReturn(Collections.emptyList());

            service.list(null);

            verify(escalationRepo).findAllByOrderByCreatedAtDesc();
            verify(escalationRepo, never()).findByStatusOrderByCreatedAtDesc(any());
        }

        @Test
        void list_whenStatusProvided_filtersByStatus() {
            when(escalationRepo.findByStatusOrderByCreatedAtDesc("PENDING")).thenReturn(Collections.emptyList());

            service.list("PENDING");

            verify(escalationRepo).findByStatusOrderByCreatedAtDesc("PENDING");
        }

        @Test
        void detail_whenNotFound_throwsNotFound() {
            when(escalationRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.detail(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class RecordDirectorDecision {

        @Test
        void whenAlreadyDecided_throwsConflict() {
            EscalationCase e = EscalationCase.builder()
                .escalationCaseId(1L).conflictCase(conflictCase("Escalated"))
                .directorDecision("Đã quyết trước đó").build();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(e));

            DirectorDecisionRequest req = new DirectorDecisionRequest();
            req.setDecisionText("Quyết định mới");

            assertThatThrownBy(() -> service.recordDirectorDecision(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(escalationRepo, never()).save(any());
        }

        @Test
        void whenValid_setsDecidedStatus() {
            login();
            EscalationCase e = EscalationCase.builder()
                .escalationCaseId(1L).conflictCase(conflictCase("Escalated"))
                .directorDecision(null).build();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(e));
            when(assignmentRepo.findActiveByStaff(50)).thenReturn(Collections.emptyList());
            when(escalationRepo.save(any(EscalationCase.class))).thenAnswer(inv -> inv.getArgument(0));

            DirectorDecisionRequest req = new DirectorDecisionRequest();
            req.setDecisionText("Đồng ý giảm 30% tải");

            EscalationDto dto = service.recordDirectorDecision(1L, req);

            assertThat(dto.getStatus()).isEqualTo("DECIDED");
            assertThat(dto.getDirectorDecision()).isEqualTo("Đồng ý giảm 30% tải");
        }
    }

    @Nested
    class ImplementDecision {

        @Test
        void whenNoDirectorDecisionYet_throwsBadRequest() {
            EscalationCase e = EscalationCase.builder()
                .escalationCaseId(1L).conflictCase(conflictCase("Escalated"))
                .directorDecision(null).build();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(e));

            ImplementRequest req = new ImplementRequest();
            req.setImplementationNotes("Đã điều chỉnh phân bổ");

            assertThatThrownBy(() -> service.implementDecision(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(escalationRepo, never()).save(any());
        }

        @Test
        void whenValid_closesEscalationAndConflictCase() {
            login();
            ConflictCase c = conflictCase("Escalated");
            EscalationCase e = EscalationCase.builder()
                .escalationCaseId(1L).conflictCase(c)
                .directorDecision("Đồng ý giảm tải").status("DECIDED").build();
            when(escalationRepo.findById(1L)).thenReturn(Optional.of(e));
            when(assignmentRepo.findActiveByStaff(50)).thenReturn(Collections.emptyList());
            when(escalationRepo.save(any(EscalationCase.class))).thenAnswer(inv -> inv.getArgument(0));

            ImplementRequest req = new ImplementRequest();
            req.setImplementationNotes("Đã điều chỉnh phân bổ cho nhân sự");

            EscalationDto dto = service.implementDecision(1L, req);

            assertThat(dto.getStatus()).isEqualTo("CLOSED");
            // Phải đúng PascalCase "Closed" trên ConflictCase, khác "CLOSED" của ConflictService.
            assertThat(c.getStatus()).isEqualTo("Closed").isNotEqualTo("CLOSED");
            verify(conflictRepo).save(c);
        }
    }
}
