package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.conflict.CastVoteRequest;
import com.g105.prms_backend.model.dto.conflict.CloseConflictRequest;
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.RaiseConflictFlagRequest;
import com.g105.prms_backend.model.dto.conflict.RespondProposalRequest;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.ResolutionProposal;
import com.g105.prms_backend.model.entity.ResolveWay;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Vote;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.ReportRepository;
import com.g105.prms_backend.repository.ResolutionProposalRepository;
import com.g105.prms_backend.repository.ResolveWayRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.repository.VoteRepository;

/**
 * Unit test cho {@link ConflictService}.
 *
 * <p>LƯU Ý QUAN TRỌNG: ConflictService không dùng CurrentUserService chung mà
 * đọc thẳng {@link SecurityContextHolder} (currentAccount/currentStaff/currentRole).
 * Vì vậy test này KHÔNG mock CurrentUserService — thay vào đó tự dựng
 * {@link Authentication} giả và set vào SecurityContextHolder ở từng test qua
 * {@link #login}, rồi dọn sạch ở {@link #tearDown} để tránh leak context sang
 * test khác (SecurityContextHolder dùng ThreadLocal, JUnit có thể tái sử dụng
 * thread giữa các test).
 */
@ExtendWith(MockitoExtension.class)
class ConflictServiceTest {

    @Mock private ConflictCaseRepository conflictRepo;
    @Mock private ResolutionProposalRepository proposalRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private AuditLogRepository auditLogRepo;
    @Mock private ReportRepository reportRepo;
    @Mock private HiringRequestRepository hiringRequestRepo;
    @Mock private VoteRepository voteRepo;
    @Mock private ResolveWayRepository resolveWayRepo;
    @Mock private EffortCalculationService effortCalc;

    private ConflictService conflictService;

    private static final int STAFF_ID = 10;
    private static final String USERNAME = "rm.user";

    @BeforeEach
    void setUp() {
        conflictService = new ConflictService(
            conflictRepo, proposalRepo, assignmentRepo, staffRepo, userRepo,
            auditLogRepo, reportRepo, hiringRequestRepo, voteRepo, resolveWayRepo, effortCalc);
        // @Value không được @InjectMocks set tự động -> gán tay giá trị test.
        ReflectionTestUtils.setField(conflictService, "overAllocationThreshold", 100);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Đăng nhập giả với 1 role duy nhất, gắn kèm StaffMember tương ứng trong userRepo mock.
     *
     * <p>Cả 2 stub bên dưới (userRepo VÀ context.getAuthentication()) đều dùng
     * {@code lenient()}: nhiều test kiểm tra nhánh lỗi sớm (case not found, action
     * không hợp lệ, proposal not found...) khiến ConflictService throw AppException
     * TRƯỚC KHI kịp gọi currentRole()/currentAccount()/currentStaff() — tức là
     * TRƯỚC KHI đụng tới SecurityContextHolder hay userRepo. Nếu để stub strict như
     * mặc định, Mockito báo UnnecessaryStubbingException ở đúng những test đó dù bản
     * thân test hoàn toàn hợp lệ — bản chất 2 stub này vốn "có thể dùng hoặc không"
     * tuỳ nhánh code được thực thi, không phải lỗi thật.
     */
    private StaffMember login(String role) {
        StaffMember staff = StaffMember.builder().staffId(STAFF_ID).fullName("Nguyen Van A").build();
        UserAccount account = UserAccount.builder().userId(1).staff(staff).build();
        org.mockito.Mockito.lenient().when(userRepo.findByUsernameAndDeletedFalse(USERNAME))
            .thenReturn(Optional.of(account));

        Authentication auth = new UsernamePasswordAuthenticationToken(
            USERNAME, "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContext context = mock(SecurityContext.class);
        org.mockito.Mockito.lenient().when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
        return staff;
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class RaiseConflictFlag {

        @Test
        void raiseFlag_whenValidType_createsConflictCaseWithGivenType() {
            login("STAFF");
            RaiseConflictFlagRequest req = new RaiseConflictFlagRequest();
            req.setConflictType("SKILL_MISMATCH");
            req.setDescription("Không đủ kỹ năng cho task mới");

            when(conflictRepo.save(any(ConflictCase.class))).thenAnswer(inv -> {
                ConflictCase c = inv.getArgument(0);
                c.setConflictCaseId(99L);
                return c;
            });
            // toDto() gọi các repo phụ trợ -> stub tối thiểu để không NPE.
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(Collections.emptyList());
            when(proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(99L))
                .thenReturn(Collections.emptyList());

            ConflictCaseDto dto = conflictService.raiseFlag(req);

            assertThat(dto.getCaseId()).isEqualTo(99L);
            verify(auditLogRepo).save(any());

            // Xác nhận đúng type + prefix mô tả tự báo cáo được ghi vào entity trước khi save.
            var captor = org.mockito.ArgumentCaptor.forClass(ConflictCase.class);
            verify(conflictRepo).save(captor.capture());
            assertThat(captor.getValue().getConflictType()).isEqualTo("SKILL_MISMATCH");
            assertThat(captor.getValue().getDescription()).startsWith("[Staff tự báo cáo]");
            assertThat(captor.getValue().getStatus()).isEqualTo("DETECTED");
        }

        @Test
        void raiseFlag_whenTypeNotInAllowList_fallsBackToOther() {
            // Theo Javadoc DTO: service KHÔNG chặn giá trị lạ, tự quy về OTHER thay vì ném lỗi.
            login("STAFF");
            RaiseConflictFlagRequest req = new RaiseConflictFlagRequest();
            req.setConflictType("KHONG_TON_TAI");
            req.setDescription("mô tả");

            when(conflictRepo.save(any(ConflictCase.class))).thenAnswer(inv -> inv.getArgument(0));
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(BigDecimal.ZERO);
            when(assignmentRepo.findActiveByStaff(STAFF_ID)).thenReturn(Collections.emptyList());
            when(proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(any()))
                .thenReturn(Collections.emptyList());

            conflictService.raiseFlag(req);

            var captor = org.mockito.ArgumentCaptor.forClass(ConflictCase.class);
            verify(conflictRepo).save(captor.capture());
            assertThat(captor.getValue().getConflictType()).isEqualTo("OTHER");
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class CastVote {

        @Test
        void castVote_whenProposalNotFound_throwsNotFound() {
            login("RESOURCE_MANAGER");
            when(proposalRepo.findById(1L)).thenReturn(Optional.empty());
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> conflictService.castVote(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(voteRepo, never()).save(any());
        }

        @Test
        void castVote_whenConflictClosed_throwsConflict() {
            login("RESOURCE_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(5L).status("CLOSED").build();
            ResolutionProposal proposal = ResolutionProposal.builder()
                .proposalId(1L).conflictCase(conflict).build();
            when(proposalRepo.findById(1L)).thenReturn(Optional.of(proposal));
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("APPROVE");

            assertThatThrownBy(() -> conflictService.castVote(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void castVote_whenAlreadyVoted_throwsConflict() {
            login("PROJECT_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(5L).status("ANALYSING").build();
            ResolutionProposal proposal = ResolutionProposal.builder()
                .proposalId(1L).conflictCase(conflict).build();
            when(proposalRepo.findById(1L)).thenReturn(Optional.of(proposal));
            when(voteRepo.findByProposal_ProposalIdAndVoterStaff_StaffId(1L, STAFF_ID))
                .thenReturn(Optional.of(Vote.builder().voteId(1L).build()));
            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("REJECT");

            assertThatThrownBy(() -> conflictService.castVote(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void castVote_whenValid_mapsUiDecisionToDbDecisionAndSaves() {
            // APPROVE (UI) phải được lưu xuống DB thành AGREE (chk_vote_decision).
            login("TEAM_LEAD");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(5L).status("ANALYSING").build();
            ResolutionProposal proposal = ResolutionProposal.builder()
                .proposalId(1L).conflictCase(conflict).optionType("REDUCE_ALLOCATION").build();
            when(proposalRepo.findById(1L)).thenReturn(Optional.of(proposal));
            when(voteRepo.findByProposal_ProposalIdAndVoterStaff_StaffId(1L, STAFF_ID))
                .thenReturn(Optional.empty());
            when(resolveWayRepo.findByCode("REDUCE_ALLOCATION"))
                .thenReturn(Optional.of(ResolveWay.builder().resolveWayId(1).code("REDUCE_ALLOCATION").build()));

            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("APPROVE");
            req.setComment("Đồng ý giảm tải");

            conflictService.castVote(1L, req);

            var captor = org.mockito.ArgumentCaptor.forClass(Vote.class);
            verify(voteRepo).save(captor.capture());
            assertThat(captor.getValue().getDecision()).isEqualTo("AGREE");
        }

        @Test
        void castVote_whenResolveWayCodeUnknown_lazilyCreatesIt() {
            // Cột vote.resolve_way_id NOT NULL nên optionType chưa có trong danh mục
            // phải được service tự tạo mới thay vì ném lỗi (đúng Javadoc ensureResolveWay).
            login("RESOURCE_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(5L).status("ANALYSING").build();
            ResolutionProposal proposal = ResolutionProposal.builder()
                .proposalId(2L).conflictCase(conflict).optionType("NEW_TYPE").build();
            when(proposalRepo.findById(2L)).thenReturn(Optional.of(proposal));
            when(voteRepo.findByProposal_ProposalIdAndVoterStaff_StaffId(2L, STAFF_ID))
                .thenReturn(Optional.empty());
            when(resolveWayRepo.findByCode("NEW_TYPE")).thenReturn(Optional.empty());
            when(resolveWayRepo.save(any(ResolveWay.class))).thenAnswer(inv -> inv.getArgument(0));

            CastVoteRequest req = new CastVoteRequest();
            req.setDecision("REJECT");

            conflictService.castVote(2L, req);

            verify(resolveWayRepo).save(any(ResolveWay.class));
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class CloseConflict {

        @Test
        void close_whenInvalidAction_throwsBadRequest() {
            login("RESOURCE_MANAGER");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(ConflictCase.builder()
                .conflictCaseId(1L).status("ANALYSING").build()));
            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("INVALID");

            assertThatThrownBy(() -> conflictService.close(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void close_resolveWithPendingProposalsAndNoForce_throwsConflict() {
            login("RESOURCE_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build();
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(conflict));
            when(proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(1L))
                .thenReturn(List.of(ResolutionProposal.builder()
                    .proposalId(1L).responseStatus("Pending").build()));

            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("RESOLVE");
            req.setForce(false);

            assertThatThrownBy(() -> conflictService.close(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(conflictRepo, never()).save(any());
        }

        @Test
        void close_resolveWithForce_closesDespitePendingProposals() {
            login("RESOURCE_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build();
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(conflict));
            when(proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(1L))
                .thenReturn(List.of(ResolutionProposal.builder()
                    .proposalId(1L).responseStatus("Pending").build()));

            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("RESOLVE");
            req.setForce(true);

            conflictService.close(1L, req);

            assertThat(conflict.getStatus()).isEqualTo("CLOSED");
            verify(auditLogRepo).save(any());
        }

        @Test
        void close_escalate_setsStatusToRaisingNotPascalCaseEscalated() {
            // ĐIỂM MẤU CHỐT (đã ghi rõ trong Javadoc entity ConflictCase): ConflictService
            // dùng chữ hoa toàn phần cho status ("RAISING"), trong khi EscalationService
            // dùng PascalCase ("Escalated"/"Closed") ở EscalationCase. Hai luồng KHÔNG
            // dùng chung 1 tập giá trị trạng thái trên cùng field `status` của ConflictCase,
            // nên test này khoá chặt: sau close(ESCALATE), ConflictCase.status phải là đúng
            // "RAISING" (kiểu ConflictService dùng) — không lẫn qua "Escalated".
            login("RESOURCE_MANAGER");
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build();
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(conflict));

            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("ESCALATE");

            conflictService.close(1L, req);

            assertThat(conflict.getStatus())
                .as("ConflictService phải luôn set status UPPERCASE, không phải PascalCase kiểu EscalationService")
                .isEqualTo("RAISING")
                .isNotEqualTo("Escalated");
        }

        @Test
        void close_whenCaseNotFound_throwsNotFound() {
            login("RESOURCE_MANAGER");
            when(conflictRepo.findById(1L)).thenReturn(Optional.empty());
            CloseConflictRequest req = new CloseConflictRequest();
            req.setAction("RESOLVE");

            assertThatThrownBy(() -> conflictService.close(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class Propose {

        @Test
        void propose_whenCaseNotAnalysing_throwsBadRequest() {
            login("RESOURCE_MANAGER");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("DETECTED").build()));

            ProposeResolutionRequest req = new ProposeResolutionRequest();
            req.setOptionType("REDUCE_ALLOCATION");

            assertThatThrownBy(() -> conflictService.propose(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(proposalRepo, never()).save(any());
        }

        @Test
        void propose_whenAnalysing_savesWithPendingStatus() {
            login("TEAM_LEAD");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build()));

            ProposeResolutionRequest req = new ProposeResolutionRequest();
            req.setOptionType("REASSIGN");
            req.setDescription("Chuyển sang người khác");

            conflictService.propose(1L, req);

            var captor = org.mockito.ArgumentCaptor.forClass(ResolutionProposal.class);
            verify(proposalRepo).save(captor.capture());
            assertThat(captor.getValue().getResponseStatus()).isEqualTo("Pending");
            assertThat(captor.getValue().getOptionType()).isEqualTo("REASSIGN");
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class Respond {

        @Test
        void respond_whenCaseAlreadyClosed_throwsConflict() {
            login("PROJECT_MANAGER");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("CLOSED").build()));

            RespondProposalRequest req = new RespondProposalRequest();
            req.setAction("Accept");

            assertThatThrownBy(() -> conflictService.respond(1L, 2L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void respond_whenActionAccept_caseInsensitive_marksAccepted() {
            login("TEAM_LEAD");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build()));
            when(proposalRepo.findById(2L)).thenReturn(Optional.of(
                ResolutionProposal.builder().proposalId(2L).description("Đề xuất X").build()));

            RespondProposalRequest req = new RespondProposalRequest();
            req.setAction("accept"); // chữ thường, service dùng equalsIgnoreCase

            conflictService.respond(1L, 2L, req);

            var captor = org.mockito.ArgumentCaptor.forClass(ResolutionProposal.class);
            verify(proposalRepo).save(captor.capture());
            assertThat(captor.getValue().getResponseStatus()).isEqualTo("Accepted");
        }

        @Test
        void respond_whenActionAnythingElse_marksRejected() {
            login("PROJECT_MANAGER");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build()));
            when(proposalRepo.findById(2L)).thenReturn(Optional.of(
                ResolutionProposal.builder().proposalId(2L).description("Đề xuất X").build()));

            RespondProposalRequest req = new RespondProposalRequest();
            req.setAction("khong-dong-y");

            conflictService.respond(1L, 2L, req);

            var captor = org.mockito.ArgumentCaptor.forClass(ResolutionProposal.class);
            verify(proposalRepo).save(captor.capture());
            assertThat(captor.getValue().getResponseStatus()).isEqualTo("Rejected");
        }

        @Test
        void respond_appendsCounterCommentToDescription() {
            login("TEAM_LEAD");
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(
                ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build()));
            when(proposalRepo.findById(2L)).thenReturn(Optional.of(
                ResolutionProposal.builder().proposalId(2L).description("Đề xuất gốc").build()));

            RespondProposalRequest req = new RespondProposalRequest();
            req.setAction("Reject");
            req.setCounterComment("Không khả thi vì lịch trùng");

            conflictService.respond(1L, 2L, req);

            var captor = org.mockito.ArgumentCaptor.forClass(ResolutionProposal.class);
            verify(proposalRepo).save(captor.capture());
            assertThat(captor.getValue().getDescription())
                .contains("Đề xuất gốc")
                .contains("Không khả thi vì lịch trùng");
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class ListByRole {

        @Test
        void list_asResourceManager_queriesAllOrByStatus() {
            login("RESOURCE_MANAGER");
            when(conflictRepo.findByStatusOrderByDetectedAtDesc("DETECTED"))
                .thenReturn(Collections.emptyList());

            conflictService.list("DETECTED");

            verify(conflictRepo).findByStatusOrderByDetectedAtDesc("DETECTED");
            verify(conflictRepo, never()).findAllByOrderByDetectedAtDesc();
        }

        @Test
        void list_asProjectManager_queriesByPmStaffId() {
            login("PROJECT_MANAGER");
            when(conflictRepo.findByPmStaffId(STAFF_ID)).thenReturn(Collections.emptyList());

            conflictService.list(null);

            verify(conflictRepo).findByPmStaffId(STAFF_ID);
        }

        @Test
        void list_asTeamLead_queriesByTeamLeadStaffId() {
            login("TEAM_LEAD");
            when(conflictRepo.findByTeamLeadStaffId(STAFF_ID)).thenReturn(Collections.emptyList());

            conflictService.list(null);

            verify(conflictRepo).findByTeamLeadStaffId(STAFF_ID);
        }

        @Test
        void list_asRoleWithNoMapping_returnsEmptyWithoutQuerying() {
            // Role hợp lệ để đăng nhập nhưng không nằm trong bất kỳ nhánh if nào của list()
            // (ví dụ ADMIN) -> phải rơi vào else trả rỗng, không được gọi repo bừa.
            login("ADMIN");

            List<ConflictCaseDto> result = conflictService.list(null);

            assertThat(result).isEmpty();
            verify(conflictRepo, never()).findAllByOrderByDetectedAtDesc();
            verify(conflictRepo, never()).findByPmStaffId(anyInt());
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class AutoDetection {

        @Test
        void checkAndCreateConflictCase_whenOverThresholdAndNoExisting_createsCase() {
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(new BigDecimal("120"));
            when(conflictRepo.findAllByOrderByDetectedAtDesc()).thenReturn(Collections.emptyList());
            when(staffRepo.findById(STAFF_ID)).thenReturn(
                Optional.of(StaffMember.builder().staffId(STAFF_ID).fullName("Le Van B").build()));

            conflictService.checkAndCreateConflictCase(STAFF_ID);

            var captor = org.mockito.ArgumentCaptor.forClass(ConflictCase.class);
            verify(conflictRepo).save(captor.capture());
            assertThat(captor.getValue().getConflictType()).isEqualTo("OVER_ALLOCATION");
            assertThat(captor.getValue().getStatus()).isEqualTo("DETECTED");
        }

        @Test
        void checkAndCreateConflictCase_whenUnderThreshold_doesNothing() {
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(new BigDecimal("80"));

            conflictService.checkAndCreateConflictCase(STAFF_ID);

            verify(conflictRepo, never()).save(any());
            // Không được đi tới findAllByOrderByDetectedAtDesc() vì đã return sớm ở nhánh threshold.
            verify(conflictRepo, never()).findAllByOrderByDetectedAtDesc();
        }

        @Test
        void checkAndCreateConflictCase_whenOverThresholdButActiveCaseExists_dedupsSilently() {
            when(assignmentRepo.sumAllocationByStaff(STAFF_ID)).thenReturn(new BigDecimal("150"));
            ConflictCase existing = ConflictCase.builder()
                .staff(StaffMember.builder().staffId(STAFF_ID).build())
                .status("ANALYSING").build();
            when(conflictRepo.findAllByOrderByDetectedAtDesc()).thenReturn(List.of(existing));

            conflictService.checkAndCreateConflictCase(STAFF_ID);

            verify(conflictRepo, never()).save(any());
        }

        @Test
        void createLeaveConflict_whenNoExistingActiveCase_createsNewLeaveConflictCase() {
            when(conflictRepo.findAllByOrderByDetectedAtDesc()).thenReturn(Collections.emptyList());
            when(staffRepo.findById(STAFF_ID)).thenReturn(
                Optional.of(StaffMember.builder().staffId(STAFF_ID).fullName("Tran Thi C").build()));

            conflictService.createLeaveConflict(STAFF_ID, "Nghỉ phép trùng phân bổ dự án X");

            var captor = org.mockito.ArgumentCaptor.forClass(ConflictCase.class);
            verify(conflictRepo).save(captor.capture());
            assertThat(captor.getValue().getConflictType()).isEqualTo("LEAVE_CONFLICT");
        }

        @Test
        void createLeaveConflict_whenActiveLeaveConflictAlreadyExists_dedupsSilently() {
            ConflictCase existing = ConflictCase.builder()
                .staff(StaffMember.builder().staffId(STAFF_ID).build())
                .conflictType("LEAVE_CONFLICT").status("DETECTED").build();
            when(conflictRepo.findAllByOrderByDetectedAtDesc()).thenReturn(List.of(existing));

            conflictService.createLeaveConflict(STAFF_ID, "mô tả");

            verify(conflictRepo, never()).save(any());
        }
    }

    // ────────────────────────────────────────────────────────────────
    @Nested
    class ReadableCaseAccessControl {

        @Test
        void detail_whenPmNotOwnerOfRelatedProject_throwsForbidden() {
            // affectedStaffId KHÁC staffId của PM đang login, để phản ánh đúng tình huống
            // thật: PM xem hồ sơ xung đột của một nhân sự không thuộc dự án mình quản lý.
            login("PROJECT_MANAGER");
            int affectedStaffId = 77;
            StaffMember affectedStaff = StaffMember.builder().staffId(affectedStaffId).fullName("Nguyen Van D").build();
            ConflictCase conflict = ConflictCase.builder().conflictCaseId(1L).staff(affectedStaff).status("DETECTED").build();
            when(conflictRepo.findById(1L)).thenReturn(Optional.of(conflict));
            // readableCase() tra active assignment của NHÂN SỰ BỊ ẢNH HƯỞNG (không phải của
            // PM đang login), rồi kiểm tra project sở hữu bởi PM đang login có nằm trong đó không.
            when(assignmentRepo.findActiveByStaff(affectedStaffId)).thenReturn(Collections.emptyList());

            assertThatThrownBy(() -> conflictService.detail(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void detail_whenCaseNotFound_throwsNotFound() {
            login("RESOURCE_MANAGER");
            when(conflictRepo.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> conflictService.detail(99L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
