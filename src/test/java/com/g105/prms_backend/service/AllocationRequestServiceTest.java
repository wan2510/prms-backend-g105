package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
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
import org.springframework.test.util.ReflectionTestUtils;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.allocationrequest.AllocationRequestDto;
import com.g105.prms_backend.model.dto.allocationrequest.ConfirmAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.CreateAllocationRequestReq;
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.TeamLeadOptionDto;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

/**
 * Unit test cho {@link AllocationRequestService} — ĐỢT 1: nhóm method PM dùng
 * để tạo/sửa/huỷ yêu cầu và các danh sách hỗ trợ ({@code create}, {@code update},
 * {@code cancel}, {@code listMine}, {@code teamLeadOptions}).
 *
 * <p>Service này có 878 dòng / 13 public method — quá lớn để phủ hết trong 1
 * lần, nên chia theo đúng ranh giới nghiệp vụ PM/TL/PM-duyệt như kế hoạch đã
 * ghi chú. Đợt sau sẽ viết tiếp {@code confirm}, {@code approve}, {@code reject},
 * {@code changeCandidate}, {@code raiseConflict}, {@code candidatesForTl}.
 *
 * <p>LƯU Ý: khác với ConflictService (đọc SecurityContextHolder trực tiếp),
 * service này dùng {@link CurrentUserService} chung — nên chỉ cần mock
 * {@code currentUser.getStaff()}, không cần dựng SecurityContext thủ công.
 */
@ExtendWith(MockitoExtension.class)
class AllocationRequestServiceTest {

    @Mock private AllocationRequestRepository reqRepo;
    @Mock private ProjectRepository projectRepo;
    @Mock private TaskRepository taskRepo;
    @Mock private StaffMemberRepository staffRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private CurrentUserService currentUser;
    @Mock private ConflictService conflictService;
    @Mock private AuditService auditService;
    @Mock private EntityManager em;
    @Mock private Query nativeQuery;

    private AllocationRequestService service;

    private static final Integer PM_STAFF_ID = 1;

    @BeforeEach
    void setUp() {
        service = new AllocationRequestService(
            reqRepo, projectRepo, taskRepo, staffRepo, assignmentRepo,
            jobPositionRepo, jobLevelRepo, skillsetRepo, currentUser, conflictService, auditService);
        // @PersistenceContext là field injection, không đi qua constructor
        // @RequiredArgsConstructor -> phải gán tay bằng ReflectionTestUtils,
        // giống cách xử lý @Value ở ConflictServiceTest.
        ReflectionTestUtils.setField(service, "em", em);
    }

    private StaffMember pmStaff() {
        return StaffMember.builder().staffId(PM_STAFF_ID).fullName("PM Nguyen").build();
    }

    private Project ownedProject(boolean deleted) {
        return Project.builder()
            .projectId(100L)
            .projectName("Dự án Alpha")
            .ownerPm(pmStaff())
            .deleted(deleted)
            .startDate(LocalDate.of(2026, 1, 1))
            .endDate(LocalDate.of(2026, 12, 31))
            .build();
    }

    private CreateAllocationRequestReq validCreateReq() {
        CreateAllocationRequestReq req = new CreateAllocationRequestReq();
        req.setProjectId(100L);
        req.setEffortPercent(new BigDecimal("50"));
        req.setStartDate(LocalDate.of(2026, 2, 1));
        req.setEndDate(LocalDate.of(2026, 3, 1));
        return req;
    }

    @Nested
    class Create {

        @Test
        void create_whenProjectNotFound_throwsNotFound() {
            when(projectRepo.findById(100L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void create_whenProjectDeleted_throwsNotFound() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(true)));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void create_whenNotOwnerPm_throwsForbidden() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            // PM đang login khác với PM sở hữu dự án (staffId 999 != 1).
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void create_whenEndDateBeforeStartDate_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            CreateAllocationRequestReq req = validCreateReq();
            req.setStartDate(LocalDate.of(2026, 3, 1));
            req.setEndDate(LocalDate.of(2026, 2, 1)); // trước startDate

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void create_whenEffortOutOfRange_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            CreateAllocationRequestReq req = validCreateReq();
            req.setEffortPercent(new BigDecimal("150")); // > 100

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void create_whenWindowOutsideProjectTimeline_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            CreateAllocationRequestReq req = validCreateReq();
            // Dự án chạy 2026-01-01 -> 2026-12-31; yêu cầu vượt ra ngoài mốc cuối.
            req.setStartDate(LocalDate.of(2026, 12, 1));
            req.setEndDate(LocalDate.of(2027, 1, 15));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void create_whenValid_savesWithSubmittedStatusAndReturnsDto() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> {
                AllocationRequest ar = inv.getArgument(0);
                ar.setId(1L);
                return ar;
            });

            AllocationRequestDto dto = service.create(validCreateReq());

            assertThat(dto.getId()).isEqualTo(1L);
            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
            verify(reqRepo).save(any(AllocationRequest.class));
        }

        @Test
        void create_whenQuantityGreaterThan1_savesMultipleRequestsOnePerPerson() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> {
                AllocationRequest ar = inv.getArgument(0);
                ar.setId(System.nanoTime()); // id giả, chỉ cần khác null
                return ar;
            });

            CreateAllocationRequestReq req = validCreateReq();
            req.setQuantity(3); // cần 3 người -> tách thành 3 AllocationRequest riêng

            service.create(req);

            verify(reqRepo, org.mockito.Mockito.times(3)).save(any(AllocationRequest.class));
        }

        @Test
        void create_whenTaskNotBelongToProject_throwsBadRequest() {
            when(projectRepo.findById(100L)).thenReturn(Optional.of(ownedProject(false)));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            Project otherProject = Project.builder().projectId(200L).build();
            var task = com.g105.prms_backend.model.entity.Task.builder()
                .taskId(5L).project(otherProject).build();
            when(taskRepo.findById(5L)).thenReturn(Optional.of(task));

            CreateAllocationRequestReq req = validCreateReq();
            req.setTaskId(5L);

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    class Update {

        private AllocationRequest existing(String status) {
            return AllocationRequest.builder()
                .id(1L)
                .project(ownedProject(false))
                .requestedByPm(pmStaff())
                .status(status)
                .deleted(false)
                .build();
        }

        private UpdateAllocationRequestReq validUpdateReq() {
            UpdateAllocationRequestReq req = new UpdateAllocationRequestReq();
            req.setEffortPercent(new BigDecimal("60"));
            req.setStartDate(LocalDate.of(2026, 2, 1));
            req.setEndDate(LocalDate.of(2026, 3, 1));
            return req;
        }

        @Test
        void update_whenNotFound_throwsNotFound() {
            when(reqRepo.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(1L, validUpdateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void update_whenNotOwnerPm_throwsForbidden() {
            when(reqRepo.findById(1L)).thenReturn(Optional.of(existing("SUBMITTED")));
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());

            assertThatThrownBy(() -> service.update(1L, validUpdateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void update_whenStatusAlreadyReviewed_throwsConflict() {
            // Đã REVIEWED nghĩa là TL gửi ứng viên rồi -> PM không được sửa nữa,
            // phải từ chối để yêu cầu quay lại hàng đợi trước.
            when(reqRepo.findById(1L)).thenReturn(Optional.of(existing("REVIEWED")));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            assertThatThrownBy(() -> service.update(1L, validUpdateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void update_whenValid_savesAndKeepsStatus() {
            when(reqRepo.findById(1L)).thenReturn(Optional.of(existing("SUBMITTED")));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.update(1L, validUpdateReq());

            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
            verify(reqRepo).save(any(AllocationRequest.class));
        }
    }

    @Nested
    class Cancel {

        @Test
        void cancel_whenStatusOpen_setsCancelled() {
            AllocationRequest ar = AllocationRequest.builder()
                .id(1L).requestedByPm(pmStaff()).status("SUBMITTED").build();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.cancel(1L);

            assertThat(dto.getStatus()).isEqualTo("CANCELLED");
        }

        @Test
        void cancel_whenAlreadyAllocated_throwsConflict() {
            // ALLOCATED không nằm trong tập isOpen() (SUBMITTED/PENDING/REVIEWED).
            AllocationRequest ar = AllocationRequest.builder()
                .id(1L).requestedByPm(pmStaff()).status("ALLOCATED").build();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));
            when(currentUser.getStaff()).thenReturn(pmStaff());

            assertThatThrownBy(() -> service.cancel(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void cancel_whenSoftDeleted_throwsNotFound() {
            AllocationRequest ar = AllocationRequest.builder()
                .id(1L).status("SUBMITTED").deleted(true).build();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            assertThatThrownBy(() -> service.cancel(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class ListingAndOptions {

        @Test
        void listMine_returnsOnlyPmOwnRequests() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID))
                .thenReturn(List.of(AllocationRequest.builder().id(1L).status("SUBMITTED").build()));

            List<AllocationRequestDto> result = service.listMine();

            assertThat(result).hasSize(1);
            verify(reqRepo).findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(PM_STAFF_ID);
        }

        @Test
        void teamLeadOptions_mapsStaffCountFromCandidateList() {
            StaffMember tl = StaffMember.builder().staffId(5).fullName("TL A").build();
            when(staffRepo.findAllTeamLeads()).thenReturn(List.of(tl));
            when(staffRepo.findStaffCandidatesByTeamLead(5))
                .thenReturn(List.of(StaffMember.builder().staffId(10).build(),
                                     StaffMember.builder().staffId(11).build()));

            List<TeamLeadOptionDto> result = service.teamLeadOptions();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getStaffCount()).isEqualTo(2);
        }

        @Test
        void teamLeadOptions_whenNoTeamLeads_returnsEmptyList() {
            when(staffRepo.findAllTeamLeads()).thenReturn(Collections.emptyList());

            List<TeamLeadOptionDto> result = service.teamLeadOptions();

            assertThat(result).isEmpty();
        }
    }

    // ────────────────────────────────────────────────────────────────
    // ĐỢT 2: confirm / changeCandidate / approve / reject / raiseConflict
    // ────────────────────────────────────────────────────────────────

    private StaffMember tlStaff() {
        return StaffMember.builder().staffId(5).fullName("TL Tran").build();
    }

    private StaffMember candidateStaff() {
        return StaffMember.builder().staffId(10).fullName("Nguyen Van Ung Vien").build();
    }

    private AllocationRequest reviewedRequest() {
        return AllocationRequest.builder()
            .id(1L)
            .project(Project.builder().projectId(100L).projectName("Dự án Alpha").build())
            .requestedByPm(pmStaff())
            .reviewedByTl(tlStaff())
            .requestedStaff(candidateStaff())
            .effortPercent(new BigDecimal("50"))
            .startDate(LocalDate.of(2026, 2, 1))
            .endDate(LocalDate.of(2026, 3, 1))
            .status("REVIEWED")
            .build();
    }

    private AllocationRequest submittedRequestAssignedToTl() {
        return AllocationRequest.builder()
            .id(1L)
            .project(Project.builder().projectId(100L).build())
            .requestedByPm(pmStaff())
            .reviewedByTl(tlStaff())
            .effortPercent(new BigDecimal("50"))
            .startDate(LocalDate.of(2026, 2, 1))
            .endDate(LocalDate.of(2026, 3, 1))
            .status("SUBMITTED")
            .build();
    }

    @Nested
    class Confirm {

        private ConfirmAllocationReq req() {
            ConfirmAllocationReq req = new ConfirmAllocationReq();
            req.setCandidateStaffId(10);
            req.setNote("TL đề xuất");
            return req;
        }

        @Test
        void confirm_whenNotAssignedTl_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(submittedRequestAssignedToTl()));

            assertThatThrownBy(() -> service.confirm(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void confirm_whenStatusNotSubmittedOrPending_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            AllocationRequest already = submittedRequestAssignedToTl();
            already.setStatus("ALLOCATED");
            when(reqRepo.findById(1L)).thenReturn(Optional.of(already));

            assertThatThrownBy(() -> service.confirm(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void confirm_whenCandidateNotInTlTeam_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(submittedRequestAssignedToTl()));
            when(staffRepo.findStaffCandidatesByTeamLead(5)).thenReturn(Collections.emptyList());

            assertThatThrownBy(() -> service.confirm(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void confirm_whenCandidateAlreadySentInSameProject_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            AllocationRequest ar = submittedRequestAssignedToTl();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));
            when(staffRepo.findStaffCandidatesByTeamLead(5)).thenReturn(List.of(candidateStaff()));
            when(staffRepo.findById(10)).thenReturn(Optional.of(candidateStaff()));

            // Yêu cầu KHÁC cùng dự án đã có ứng viên này ở trạng thái REVIEWED -> trùng.
            AllocationRequest otherReq = AllocationRequest.builder()
                .id(2L)
                .project(Project.builder().projectId(100L).build())
                .requestedStaff(candidateStaff())
                .status("REVIEWED")
                .build();
            when(reqRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(100L))
                .thenReturn(List.of(otherReq));

            assertThatThrownBy(() -> service.confirm(1L, req()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(reqRepo, never()).save(any());
        }

        @Test
        void confirm_whenValid_setsReviewedStatusAndReturnsDto() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            AllocationRequest ar = submittedRequestAssignedToTl();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));
            when(staffRepo.findStaffCandidatesByTeamLead(5)).thenReturn(List.of(candidateStaff()));
            when(staffRepo.findById(10)).thenReturn(Optional.of(candidateStaff()));
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(10)).thenReturn(Collections.emptyList());
            when(reqRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(100L))
                .thenReturn(Collections.emptyList());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.confirm(1L, req());

            assertThat(dto.getStatus()).isEqualTo("REVIEWED");
            assertThat(dto.getRequestedStaffId()).isEqualTo(10);
        }
    }

    @Nested
    class ChangeCandidate {

        private ConfirmAllocationReq req(int candidateId) {
            ConfirmAllocationReq req = new ConfirmAllocationReq();
            req.setCandidateStaffId(candidateId);
            return req;
        }

        @Test
        void changeCandidate_whenStatusNotReviewed_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(submittedRequestAssignedToTl()));

            assertThatThrownBy(() -> service.changeCandidate(1L, req(11)))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void changeCandidate_whenSameAsCurrentCandidate_throwsBadRequest() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));

            // candidateStaffId=10 trùng với requestedStaff hiện tại (staffId 10).
            assertThatThrownBy(() -> service.changeCandidate(1L, req(10)))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void changeCandidate_whenValid_updatesCandidateKeepsReviewedStatus() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));

            StaffMember newCandidate = StaffMember.builder().staffId(11).fullName("Ung Vien Khac").build();
            when(staffRepo.findStaffCandidatesByTeamLead(5)).thenReturn(List.of(newCandidate));
            when(staffRepo.findById(11)).thenReturn(Optional.of(newCandidate));
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(11)).thenReturn(Collections.emptyList());
            when(reqRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(100L))
                .thenReturn(Collections.emptyList());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.changeCandidate(1L, req(11));

            assertThat(dto.getStatus()).isEqualTo("REVIEWED"); // không đổi trạng thái
            assertThat(dto.getRequestedStaffId()).isEqualTo(11);
        }
    }

    @Nested
    class Approve {

        @BeforeEach
        void stubEntityManagerChain() {
            // approve() dùng em.createNativeQuery(...).setParameter(...).executeUpdate()
            // để INSERT bảng allocation trực tiếp (Assignment entity không map hết cột).
            lenient().when(em.createNativeQuery(any(String.class))).thenReturn(nativeQuery);
            lenient().when(nativeQuery.setParameter(anyInt(), any())).thenReturn(nativeQuery);
            lenient().when(nativeQuery.executeUpdate()).thenReturn(1);
        }

        @Test
        void approve_whenNotOwnerPm_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));

            assertThatThrownBy(() -> service.approve(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void approve_whenStatusNotReviewed_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest();
            ar.setStatus("SUBMITTED");
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            assertThatThrownBy(() -> service.approve(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void approve_whenNoCandidate_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest();
            ar.setRequestedStaff(null);
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            assertThatThrownBy(() -> service.approve(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void approve_whenDuplicateAllocationInSameProject_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            Assignment overlappingSameProject = Assignment.builder()
                .project(Project.builder().projectId(100L).build())
                .status("confirmed")
                .startDate(LocalDate.of(2026, 2, 10))
                .endDate(LocalDate.of(2026, 2, 20))
                .allocationPercent(new BigDecimal("30"))
                .build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(10))
                .thenReturn(List.of(overlappingSameProject));

            assertThatThrownBy(() -> service.approve(1L))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(em, never()).createNativeQuery(any(String.class));
        }

        @Test
        void approve_whenValid_insertsAllocationAndSetsStatusAllocated() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest();
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(10)).thenReturn(Collections.emptyList());
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.approve(1L);

            assertThat(dto.getStatus()).isEqualTo("ALLOCATED");
            verify(em).createNativeQuery(any(String.class));
            verify(nativeQuery).executeUpdate();
            // GBR-01: sau khi sinh allocation phải tự kiểm tra over-allocation.
            verify(conflictService).checkAndCreateConflictCase(10);
        }

        @Test
        void approve_whenOverCapacity_stillApprovesAndTagsWarning() {
            // Nghiệp vụ 2026-07: KHÔNG chặn vượt trần ở approve(), chỉ cảnh báo.
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest(); // effort 50%
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            Assignment otherProjectHeavy = Assignment.builder()
                .project(Project.builder().projectId(200L).build()) // dự án KHÁC -> không bị chặn hard
                .status("confirmed")
                .startDate(LocalDate.of(2026, 2, 5))
                .endDate(LocalDate.of(2026, 2, 15))
                .allocationPercent(new BigDecimal("70"))
                .build();
            when(assignmentRepo.findAllByStaffOrderByStartDateDesc(10)).thenReturn(List.of(otherProjectHeavy));
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            AllocationRequestDto dto = service.approve(1L);

            assertThat(dto.getStatus()).isEqualTo("ALLOCATED"); // vẫn duyệt, không chặn
            assertThat(dto.getReviewNote()).contains("Vượt công suất");
        }
    }

    @Nested
    class Reject {

        @Test
        void reject_whenStatusNotReviewed_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            AllocationRequest ar = reviewedRequest();
            ar.setStatus("SUBMITTED");
            when(reqRepo.findById(1L)).thenReturn(Optional.of(ar));

            RejectAllocationReq req = new RejectAllocationReq();
            req.setReason("không phù hợp");

            assertThatThrownBy(() -> service.reject(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void reject_whenValid_returnsToSubmittedAndClearsCandidate() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            RejectAllocationReq req = new RejectAllocationReq();
            req.setReason("Không đủ kỹ năng");

            AllocationRequestDto dto = service.reject(1L, req);

            assertThat(dto.getStatus()).isEqualTo("SUBMITTED");
            assertThat(dto.getRequestedStaffId()).isNull(); // trả về hàng đợi
        }

        @Test
        void reject_whenReasonBlank_usesDefaultMessage() {
            when(currentUser.getStaff()).thenReturn(pmStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            RejectAllocationReq req = new RejectAllocationReq();
            req.setReason(""); // blank -> service tự thay bằng lý do mặc định

            AllocationRequestDto dto = service.reject(1L, req);

            assertThat(dto.getReviewNote()).contains("PM không chấp nhận ứng viên này");
        }
    }

    @Nested
    class RaiseConflict {

        @Test
        void raiseConflict_whenNotAssignedTl_throwsForbidden() {
            when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(999).build());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(submittedRequestAssignedToTl()));

            RaiseConflictReq req = new RaiseConflictReq();
            req.setNote("Không đủ người phù hợp");

            assertThatThrownBy(() -> service.raiseConflict(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void raiseConflict_whenAlreadyReviewed_throwsConflict() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(reviewedRequest()));

            RaiseConflictReq req = new RaiseConflictReq();

            assertThatThrownBy(() -> service.raiseConflict(1L, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void raiseConflict_whenValid_setsConflictedStatus() {
            when(currentUser.getStaff()).thenReturn(tlStaff());
            when(reqRepo.findById(1L)).thenReturn(Optional.of(submittedRequestAssignedToTl()));
            when(reqRepo.save(any(AllocationRequest.class))).thenAnswer(inv -> inv.getArgument(0));

            RaiseConflictReq req = new RaiseConflictReq();
            req.setNote("Team không còn ai rảnh");

            AllocationRequestDto dto = service.raiseConflict(1L, req);

            assertThat(dto.getStatus()).isEqualTo("CONFLICTED");
        }
    }
}
