package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;

/**
 * Repository test cho {@link SkillUpdateRequestRepository}. Setup ở
 * {@link AbstractRepositoryTest}.
 *
 * <p><b>Trọng tâm:</b> khoá lại đúng bug đã được ghi nhận trong Javadoc gốc
 * của repository — {@code existsOpenForStaffAndSkill}/{@code countOpen} liệt
 * kê status {@code ('PENDING','SCHEDULED','REVIEWED')} nhưng DB thật KHÔNG
 * BAO GIỜ lưu 2 giá trị sau (cả 2 khái niệm nghiệp vụ đó đều lưu chung là
 * {@code 'TESTING'}) -> yêu cầu đang chờ đánh giá không bị coi là "còn mở".
 */
class SkillUpdateRequestRepositoryTest extends AbstractRepositoryTest {

    @Autowired private SkillUpdateRequestRepository repo;

    private StaffMember staff;
    private Skillset skill;
    private JobLevel level;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private SkillUpdateRequest.SkillUpdateRequestBuilder baseRequest() {
        return SkillUpdateRequest.builder()
            .staff(staff).skillset(skill).requestedLevel(level)
            .justification("Đã làm dự án lớn").deleted(false);
    }

    @BeforeEach
    void setUp() {
        staff = em.persistFlushFind(newStaff("Nguyen Staff"));
        skill = em.persistFlushFind(Skillset.builder().code("JAVA" + System.nanoTime()).name("Java").active(true).build());
        level = em.persistFlushFind(JobLevel.builder().code("SR" + System.nanoTime()).name("Senior").active(true).sortOrder(1).build());
    }

    @Nested
    class ExistsOpenForStaffAndSkill {

        @Test
        void whenPending_returnsTrue() {
            em.persistAndFlush(baseRequest().status("PENDING").build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), skill.getSkillsetId())).isTrue();
        }

        @Test
        void whenTesting_bugCausesReturnsFalse() {
            // KHOÁ LẠI ĐÚNG BUG đã ghi trong Javadoc gốc: TESTING đáng lẽ phải
            // được coi là "còn mở" (đang chờ đánh giá) nhưng do query liệt kê
            // sai tên chuỗi ('SCHEDULED'/'REVIEWED' không tồn tại trong DB),
            // TESTING lọt qua guard này -> staff có thể gửi trùng yêu cầu.
            em.persistAndFlush(baseRequest().status("TESTING").build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), skill.getSkillsetId()))
                .as("Bug đã biết: TESTING không được nhận diện là 'còn mở'")
                .isFalse();
        }

        @Test
        void whenPassed_returnsFalse() {
            em.persistAndFlush(baseRequest().status("PASSED").build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), skill.getSkillsetId())).isFalse();
        }

        @Test
        void whenCancelled_returnsFalse() {
            em.persistAndFlush(baseRequest().status("CANCELLED").build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), skill.getSkillsetId())).isFalse();
        }

        @Test
        void whenPendingButDeleted_returnsFalse() {
            em.persistAndFlush(baseRequest().status("PENDING").deleted(true).build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), skill.getSkillsetId())).isFalse();
        }

        @Test
        void differentSkill_returnsFalse() {
            Skillset otherSkill = em.persistFlushFind(
                Skillset.builder().code("SQL" + System.nanoTime()).name("SQL").active(true).build());
            em.persistAndFlush(baseRequest().status("PENDING").build());
            em.clear();

            assertThat(repo.existsOpenForStaffAndSkill(staff.getStaffId(), otherSkill.getSkillsetId())).isFalse();
        }
    }

    @Nested
    class FindAllActiveAndFindByStaff {

        @Test
        void findAllActive_excludesDeleted() {
            em.persistAndFlush(baseRequest().status("PENDING").build());
            em.persistAndFlush(baseRequest().status("PENDING").deleted(true).build());
            em.clear();

            List<SkillUpdateRequest> result = repo.findAllActive();

            assertThat(result).hasSize(1);
        }

        @Test
        void findByStaff_returnsOnlyOwnRequests() {
            em.persistAndFlush(baseRequest().status("PENDING").build());
            StaffMember other = em.persistFlushFind(newStaff("Khác"));
            em.persistAndFlush(baseRequest().staff(other).status("PENDING").build());
            em.clear();

            List<SkillUpdateRequest> result = repo.findByStaff(staff.getStaffId());

            assertThat(result).hasSize(1);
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
            em.persistAndFlush(baseRequest().status("PENDING").build());
            em.clear();

            List<SkillUpdateRequest> result = repo.findByTeamLead(tl.getStaffId());

            assertThat(result).hasSize(1);
        }

        @Test
        void whenStaffHasNoTeam_excludedFromAnyTl() {
            StaffMember tl = em.persistFlushFind(newStaff("TL Tran"));
            em.persistAndFlush(baseRequest().status("PENDING").build()); // staff không có team

            List<SkillUpdateRequest> result = repo.findByTeamLead(tl.getStaffId());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class CountOpen {

        @Test
        void countsOnlyPendingDueToKnownBug() {
            em.persistAndFlush(baseRequest().status("PENDING").build());
            em.persistAndFlush(baseRequest().status("TESTING").build()); // bug: không được tính
            em.clear();

            long count = repo.countOpen();

            assertThat(count)
                .as("Bug đã biết: TESTING không được countOpen() tính vào")
                .isEqualTo(1);
        }
    }
}
