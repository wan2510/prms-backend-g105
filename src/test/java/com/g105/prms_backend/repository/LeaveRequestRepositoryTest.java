package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.LeaveRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;

/**
 * Repository test cho {@link LeaveRequestRepository}. Setup ở
 * {@link AbstractRepositoryTest}. Khác {@code SkillUpdateRequestRepository}
 * vừa test — repository này ĐÃ SỬA ĐÚNG, dùng 'ACCEPTED' thay vì 'APPROVED'
 * (bug cũ đã ghi rõ trong Javadoc gốc là đã fix) nên không cần khoá lại bug
 * nào ở đây, chỉ xác nhận hành vi hiện tại đúng như mô tả.
 */
class LeaveRequestRepositoryTest extends AbstractRepositoryTest {

    @Autowired private LeaveRequestRepository repo;

    private StaffMember staff;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private LeaveRequest.LeaveRequestBuilder baseLeave() {
        return LeaveRequest.builder()
            .staff(staff).type("ANNUAL").reason("Nghỉ phép năm").deleted(false);
    }

    @BeforeEach
    void setUp() {
        staff = em.persistFlushFind(newStaff("Nguyen Staff"));
    }

    @Nested
    class FindByStaffAndFindAllActive {

        @Test
        void findByStaff_returnsOnlyOwnRequests() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(5))
                .status("PENDING").build());
            StaffMember other = em.persistFlushFind(newStaff("Khác"));
            em.persistAndFlush(baseLeave().staff(other)
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(5))
                .status("PENDING").build());
            em.clear();

            List<LeaveRequest> result = repo.findByStaff(staff.getStaffId());

            assertThat(result).hasSize(1);
        }

        @Test
        void findAllActive_excludesDeleted() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(5))
                .status("PENDING").deleted(true).build());
            em.clear();

            List<LeaveRequest> result = repo.findAllActive();

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindByTeamLead {

        @Test
        void returnsOnlyRequestsFromOwnTeamMembers() {
            StaffMember tl = em.persistFlushFind(newStaff("TL Tran"));
            Team team = em.persistFlushFind(Team.builder().teamName("Team A").code("TA" + System.nanoTime()).teamLead(tl).build());
            staff.setTeam(team);
            em.persistAndFlush(staff);
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(5))
                .status("PENDING").build());
            em.clear();

            List<LeaveRequest> result = repo.findByTeamLead(tl.getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class ExistsOverlapping {

        @Test
        void whenAcceptedOverlaps_returnsTrue() {
            // Điểm mấu chốt: dùng 'ACCEPTED' (đúng theo DB), không phải 'APPROVED'.
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("ACCEPTED").build());
            em.clear();

            boolean result = repo.existsOverlapping(
                staff.getStaffId(), LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 15));

            assertThat(result).isTrue();
        }

        @Test
        void whenPendingOverlaps_returnsTrue() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("PENDING").build());
            em.clear();

            boolean result = repo.existsOverlapping(
                staff.getStaffId(), LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 15));

            assertThat(result).isTrue();
        }

        @Test
        void whenRejected_returnsFalse() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("REJECTED").build());
            em.clear();

            boolean result = repo.existsOverlapping(
                staff.getStaffId(), LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 15));

            assertThat(result).isFalse();
        }

        @Test
        void whenNoOverlap_returnsFalse() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 1, 1)).endDate(LocalDate.of(2026, 1, 10))
                .status("ACCEPTED").build());
            em.clear();

            boolean result = repo.existsOverlapping(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10));

            assertThat(result).isFalse();
        }
    }

    @Nested
    class ExistsOverlappingExcluding {

        @Test
        void excludesTheGivenRequestItself() {
            LeaveRequest existing = em.persistFlushFind(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("PENDING").build());
            em.clear();

            boolean result = repo.existsOverlappingExcluding(
                staff.getStaffId(), existing.getLeaveRequestId(),
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10));

            assertThat(result).isFalse();
        }

        @Test
        void stillDetectsOverlapWithOtherRequests() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("ACCEPTED").build());
            LeaveRequest editing = em.persistFlushFind(baseLeave()
                .startDate(LocalDate.of(2026, 6, 1)).endDate(LocalDate.of(2026, 6, 10))
                .status("PENDING").build());
            em.clear();

            boolean result = repo.existsOverlappingExcluding(
                staff.getStaffId(), editing.getLeaveRequestId(),
                LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 15));

            assertThat(result).isTrue();
        }
    }

    @Nested
    class FindApprovedInPeriod {

        @Test
        void onlyReturnsAcceptedStatus() {
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("ACCEPTED").build());
            em.persistAndFlush(baseLeave()
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 10))
                .status("PENDING").build());
            em.clear();

            List<LeaveRequest> result = repo.findApprovedInPeriod(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).hasSize(1);
        }
    }
}
