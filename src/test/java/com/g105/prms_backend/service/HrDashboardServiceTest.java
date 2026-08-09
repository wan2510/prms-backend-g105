package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.hr.HrDashboardDto;
import com.g105.prms_backend.model.entity.LeaveRequest;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.LeaveRequestRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * Unit test cho {@link HrDashboardService}. Trọng tâm: gộp status theo dạng
 * viết hoa (dữ liệu cũ có thể là "Active" lowercase-mixed, phải merge đúng
 * vào "ACTIVE") và đếm nhân sự nghỉ phép hôm nay không trùng lặp.
 */
@ExtendWith(MockitoExtension.class)
class HrDashboardServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private SkillUpdateRequestRepository skillRequestRepo;
    @Mock private HiringRequestRepository hiringRepo;
    @Mock private LeaveRequestRepository leaveRepo;

    private HrDashboardService service;

    @BeforeEach
    void setUp() {
        service = new HrDashboardService(staffRepo, skillRequestRepo, hiringRepo, leaveRepo);
    }

    @Nested
    class GetDashboard {

        @Test
        void mergesLegacyMixedCaseStatusIntoUppercase() {
            // Dữ liệu cũ: "Active" (PascalCase) và "ACTIVE" (đã chuẩn hoá) phải gộp làm 1.
            Object[] row1 = {"Active", 3L};
            Object[] row2 = {"ACTIVE", 2L};
            when(staffRepo.countGroupByStatus()).thenReturn(List.of(row1, row2));
            when(staffRepo.countActiveRecords()).thenReturn(10L);
            when(leaveRepo.findApprovedInPeriod(any(), any())).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.countOpen()).thenReturn(0L);
            when(staffRepo.countCreatedSince(any())).thenReturn(0L);
            when(hiringRepo.countAwaitingHrAction()).thenReturn(0L);

            HrDashboardDto dto = service.getDashboard();

            assertThat(dto.getActiveStaff()).isEqualTo(5); // 3 + 2 gộp lại
            assertThat(dto.getStaffByStatus()).containsEntry("ACTIVE", 5L);
        }

        @Test
        void whenStatusNull_groupsAsUnknown() {
            Object[] row = {null, 1L};
            when(staffRepo.countGroupByStatus()).thenReturn(Collections.singletonList(row));
            when(staffRepo.countActiveRecords()).thenReturn(1L);
            when(leaveRepo.findApprovedInPeriod(any(), any())).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.countOpen()).thenReturn(0L);
            when(staffRepo.countCreatedSince(any())).thenReturn(0L);
            when(hiringRepo.countAwaitingHrAction()).thenReturn(0L);

            HrDashboardDto dto = service.getDashboard();

            assertThat(dto.getStaffByStatus()).containsEntry("UNKNOWN", 1L);
        }

        @Test
        void inactiveStaff_isTotalMinusActive() {
            Object[] row = {"ACTIVE", 4L};
            when(staffRepo.countGroupByStatus()).thenReturn(Collections.singletonList(row));
            when(staffRepo.countActiveRecords()).thenReturn(10L);
            when(leaveRepo.findApprovedInPeriod(any(), any())).thenReturn(Collections.emptyList());
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.countOpen()).thenReturn(0L);
            when(staffRepo.countCreatedSince(any())).thenReturn(0L);
            when(hiringRepo.countAwaitingHrAction()).thenReturn(0L);

            HrDashboardDto dto = service.getDashboard();

            assertThat(dto.getTotalStaff()).isEqualTo(10);
            assertThat(dto.getInactiveStaff()).isEqualTo(6);
        }

        @Test
        void onLeaveToday_countsDistinctStaffOnly() {
            when(staffRepo.countGroupByStatus()).thenReturn(Collections.emptyList());
            when(staffRepo.countActiveRecords()).thenReturn(0L);
            StaffMember s1 = StaffMember.builder().staffId(1).build();
            LeaveRequest l1 = LeaveRequest.builder().leaveRequestId(1L).staff(s1).build();
            LeaveRequest l2 = LeaveRequest.builder().leaveRequestId(2L).staff(s1).build(); // cùng staff, 2 đợt nghỉ
            when(leaveRepo.findApprovedInPeriod(any(), any())).thenReturn(List.of(l1, l2));
            when(skillRequestRepo.findAllActive()).thenReturn(Collections.emptyList());
            when(skillRequestRepo.countOpen()).thenReturn(0L);
            when(staffRepo.countCreatedSince(any())).thenReturn(0L);
            when(hiringRepo.countAwaitingHrAction()).thenReturn(0L);

            HrDashboardDto dto = service.getDashboard();

            assertThat(dto.getStaffOnLeaveToday()).isEqualTo(1);
        }

        @Test
        void pendingAndReviewedSkillRequests_countedSeparately() {
            when(staffRepo.countGroupByStatus()).thenReturn(Collections.emptyList());
            when(staffRepo.countActiveRecords()).thenReturn(0L);
            when(leaveRepo.findApprovedInPeriod(any(), any())).thenReturn(Collections.emptyList());
            SkillUpdateRequest pending = SkillUpdateRequest.builder().skillRequestId(1L).status("PENDING").build();
            SkillUpdateRequest reviewed = SkillUpdateRequest.builder().skillRequestId(2L).status("TESTING").build();
            when(skillRequestRepo.findAllActive()).thenReturn(List.of(pending, reviewed));
            when(skillRequestRepo.countOpen()).thenReturn(2L);
            when(staffRepo.countCreatedSince(any())).thenReturn(0L);
            when(hiringRepo.countAwaitingHrAction()).thenReturn(0L);

            HrDashboardDto dto = service.getDashboard();

            assertThat(dto.getPendingSkillRequests()).isEqualTo(1);
            assertThat(dto.getReviewedAwaitingHrDecision()).isEqualTo(1);
        }
    }
}
