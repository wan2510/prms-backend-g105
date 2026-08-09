package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.dashboard.TlDashboardDto;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.EvaluationSchedule;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EvaluationScheduleRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link TlDashboardService}. LƯU Ý: {@code pendingAllocationRequestCount}
 * đếm TOÀN HỆ THỐNG các allocation request ở trạng thái SUBMITTED, KHÔNG lọc
 * riêng theo team của TL đang login — test khoá lại đúng hành vi hiện tại
 * (đáng cân nhắc có phải bug hay không, nhưng không tự ý "sửa" hộ trong test).
 */
@ExtendWith(MockitoExtension.class)
class TlDashboardServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private SkillUpdateRequestRepository skillRequestRepo;
    @Mock private EvaluationScheduleRepository evaluationRepo;
    @Mock private ConflictCaseRepository conflictRepo;
    @Mock private AllocationRequestRepository allocationRequestRepo;
    @Mock private CurrentUserService currentUser;

    private TlDashboardService service;
    private static final Integer TL_ID = 5;

    @BeforeEach
    void setUp() {
        service = new TlDashboardService(staffRepo, skillRequestRepo, evaluationRepo, conflictRepo, allocationRequestRepo, currentUser);
        when(currentUser.getStaff()).thenReturn(StaffMember.builder().staffId(TL_ID).build());
    }

    @Nested
    class GetDashboard {

        @Test
        void teamMemberCount_delegatesToCountQuery() {
            when(staffRepo.countByTeamLead(TL_ID)).thenReturn(7L);
            when(skillRequestRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(conflictRepo.findByTeamLeadStaffId(TL_ID)).thenReturn(Collections.emptyList());
            when(evaluationRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.countByStatusIgnoreCaseAndDeletedFalse("SUBMITTED")).thenReturn(0L);

            TlDashboardDto dto = service.getDashboard();

            assertThat(dto.getTeamMemberCount()).isEqualTo(7);
        }

        @Test
        void openSkillRequests_countsPendingScheduledReviewedOnly() {
            when(staffRepo.countByTeamLead(TL_ID)).thenReturn(0L);
            SkillUpdateRequest pending = SkillUpdateRequest.builder().skillRequestId(1L).status("PENDING").build();
            SkillUpdateRequest passed = SkillUpdateRequest.builder().skillRequestId(2L).status("PASSED").build();
            when(skillRequestRepo.findByTeamLead(TL_ID)).thenReturn(List.of(pending, passed));
            when(conflictRepo.findByTeamLeadStaffId(TL_ID)).thenReturn(Collections.emptyList());
            when(evaluationRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.countByStatusIgnoreCaseAndDeletedFalse("SUBMITTED")).thenReturn(0L);

            TlDashboardDto dto = service.getDashboard();

            assertThat(dto.getOpenSkillRequestCount()).isEqualTo(1);
        }

        @Test
        void teamConflicts_excludesOnlyClosed() {
            when(staffRepo.countByTeamLead(TL_ID)).thenReturn(0L);
            when(skillRequestRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            ConflictCase open = ConflictCase.builder().conflictCaseId(1L).status("ANALYSING").build();
            ConflictCase closed = ConflictCase.builder().conflictCaseId(2L).status("CLOSED").build();
            when(conflictRepo.findByTeamLeadStaffId(TL_ID)).thenReturn(List.of(open, closed));
            when(evaluationRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.countByStatusIgnoreCaseAndDeletedFalse("SUBMITTED")).thenReturn(0L);

            TlDashboardDto dto = service.getDashboard();

            assertThat(dto.getTeamConflictCount()).isEqualTo(1);
        }

        @Test
        void pendingEvaluations_countsOnlyPendingStatus() {
            when(staffRepo.countByTeamLead(TL_ID)).thenReturn(0L);
            when(skillRequestRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(conflictRepo.findByTeamLeadStaffId(TL_ID)).thenReturn(Collections.emptyList());
            EvaluationSchedule pending = EvaluationSchedule.builder().scheduleId(1L).status("PENDING").build();
            EvaluationSchedule accepted = EvaluationSchedule.builder().scheduleId(2L).status("ACCEPTED").build();
            when(evaluationRepo.findByTeamLead(TL_ID)).thenReturn(List.of(pending, accepted));
            when(allocationRequestRepo.countByStatusIgnoreCaseAndDeletedFalse("SUBMITTED")).thenReturn(0L);

            TlDashboardDto dto = service.getDashboard();

            assertThat(dto.getPendingEvaluationCount()).isEqualTo(1);
        }

        @Test
        void pendingAllocationRequests_isSystemWideNotFilteredByTeam() {
            when(staffRepo.countByTeamLead(TL_ID)).thenReturn(0L);
            when(skillRequestRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(conflictRepo.findByTeamLeadStaffId(TL_ID)).thenReturn(Collections.emptyList());
            when(evaluationRepo.findByTeamLead(TL_ID)).thenReturn(Collections.emptyList());
            when(allocationRequestRepo.countByStatusIgnoreCaseAndDeletedFalse(eq("SUBMITTED"))).thenReturn(42L);

            TlDashboardDto dto = service.getDashboard();

            assertThat(dto.getPendingAllocationRequestCount()).isEqualTo(42);
        }
    }
}
