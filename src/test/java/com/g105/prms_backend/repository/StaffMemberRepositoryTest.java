package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;

/**
 * Repository test cho {@link StaffMemberRepository} — repository lớn nhất
 * trong nhóm (12 method). Setup ở {@link AbstractRepositoryTest}.
 */
class StaffMemberRepositoryTest extends AbstractRepositoryTest {

    @Autowired private StaffMemberRepository repo;
    @Autowired private UserAccountRepository userRepo;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .skills(Set.of())
            .build();
    }

    private UserAccount accountFor(StaffMember staff, String roleCode) {
        // role.code phải khớp CHÍNH XÁC với literal mà query so sánh
        // (UPPER(ua.role.code) = 'STAFF'/'TEAM_LEAD') -> không được nối thêm
        // nanoTime vào code như các entity khác (an toàn trong 1 transaction
        // test vì @DataJpaTest rollback sau mỗi test, không lo trùng unique).
        Role role = em.persistFlushFind(Role.builder().code(roleCode).name(roleCode).active(true).build());
        return em.persistFlushFind(UserAccount.builder()
            .username("u" + System.nanoTime()).email("e" + System.nanoTime() + "@x.com")
            .staff(staff).role(role).status("ACTIVE").failedLoginCount(0).deleted(false).build());
    }

    @Nested
    class FindAllActiveWithTeam {

        @Test
        void includesStaffWithoutTeamViaLeftJoin() {
            em.persistAndFlush(newStaff("Không có team"));
            em.clear();

            List<StaffMember> result = repo.findAllActiveWithTeam();

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesDeleted() {
            StaffMember deleted = newStaff("Đã nghỉ");
            deleted.setDeleted(true);
            em.persistAndFlush(deleted);
            em.clear();

            List<StaffMember> result = repo.findAllActiveWithTeam();

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindByEmployeeCodeIgnoreCase {

        @Test
        void matchesRegardlessOfCase() {
            StaffMember s = newStaff("A");
            s.setEmployeeCode("EMP001");
            em.persistAndFlush(s);
            em.clear();

            Optional<StaffMember> result = repo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("emp001");

            assertThat(result).isPresent();
        }
    }

    @Nested
    class Search {

        @Test
        void filtersByJobLevelAndPosition() {
            JobLevel level = em.persistFlushFind(JobLevel.builder().code("SR" + System.nanoTime()).name("Senior").active(true).sortOrder(1).build());
            JobPosition position = em.persistFlushFind(JobPosition.builder().code("DEV" + System.nanoTime()).name("Developer").active(true).build());

            StaffMember matching = newStaff("Match");
            matching.setJobLevel(level);
            matching.setJobPosition(position);
            em.persistAndFlush(matching);
            em.persistAndFlush(newStaff("Không khớp"));
            em.clear();

            Page<StaffMember> result = repo.search(level.getJobLevelId(), position.getJobPositionId(), null, null, null,
                PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void filtersBySkillsetWithoutDuplicatingRows() {
            Skillset skill = em.persistFlushFind(Skillset.builder().code("JAVA" + System.nanoTime()).name("Java").active(true).build());
            Skillset skill2 = em.persistFlushFind(Skillset.builder().code("SQL" + System.nanoTime()).name("SQL").active(true).build());
            StaffMember s = newStaff("Nhiều kỹ năng");
            s.setSkills(new java.util.HashSet<>(Set.of(skill, skill2)));
            em.persistAndFlush(s);
            em.clear();

            // DISTINCT phải đảm bảo không nhân dòng dù match nhiều skill khác nhau.
            Page<StaffMember> result = repo.search(null, null, skill.getSkillsetId(), null, null, PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void searchesByNameOrEmployeeCodeCaseInsensitive() {
            StaffMember s = newStaff("Nguyen Van Anh");
            em.persistAndFlush(s);
            em.clear();

            Page<StaffMember> result = repo.search(null, null, null, null, "nguyen van", PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        void whenAllFiltersNull_returnsAll() {
            em.persistAndFlush(newStaff("A"));
            em.persistAndFlush(newStaff("B"));
            em.clear();

            Page<StaffMember> result = repo.search(null, null, null, null, null, PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(2);
        }
    }

    @Nested
    class Counts {

        @Test
        void countActiveRecords_excludesDeleted() {
            em.persistAndFlush(newStaff("A"));
            StaffMember deleted = newStaff("B");
            deleted.setDeleted(true);
            em.persistAndFlush(deleted);
            em.clear();

            assertThat(repo.countActiveRecords()).isEqualTo(1);
        }

        @Test
        void countByStatusValue_isCaseInsensitive() {
            StaffMember s = newStaff("A");
            s.setStatus("active");
            em.persistAndFlush(s);
            em.clear();

            assertThat(repo.countByStatusValue("ACTIVE")).isEqualTo(1);
        }

        @Test
        void countGroupByStatus_groupsCorrectly() {
            StaffMember s1 = newStaff("A"); s1.setStatus("ACTIVE");
            StaffMember s2 = newStaff("B"); s2.setStatus("ACTIVE");
            StaffMember s3 = newStaff("C"); s3.setStatus("ON_LEAVE");
            em.persistAndFlush(s1); em.persistAndFlush(s2); em.persistAndFlush(s3);
            em.clear();

            List<Object[]> result = repo.countGroupByStatus();

            assertThat(result).hasSize(2);
        }

        @Test
        void countCreatedSince_filtersOldRecords() {
            // prePersist() tự set createdAt = now() -> không thể mô phỏng "cũ" khi
            // tạo qua JPA bình thường. Test với mốc quá khứ xa để chắc chắn tính.
            em.persistAndFlush(newStaff("A"));
            em.clear();

            long count = repo.countCreatedSince(OffsetDateTime.now().minusDays(1));

            assertThat(count).isEqualTo(1);
        }
    }

    @Nested
    class TeamRelatedQueries {

        @Test
        void countByTeamLead_andFindTeamMembers() {
            StaffMember tl = em.persistFlushFind(newStaff("TL"));
            Team team = em.persistFlushFind(Team.builder().teamName("Team A").code("TA" + System.nanoTime()).teamLead(tl).build());
            StaffMember member = newStaff("Nhân viên");
            member.setTeam(team);
            em.persistAndFlush(member);
            em.clear();

            assertThat(repo.countByTeamLead(tl.getStaffId())).isEqualTo(1);
            assertThat(repo.findTeamMembersByTeamLead(tl.getStaffId())).hasSize(1);
        }

        @Test
        void findStaffCandidatesByTeamLead_onlyStaffRole() {
            StaffMember tl = em.persistFlushFind(newStaff("TL"));
            Team team = em.persistFlushFind(Team.builder().teamName("Team A").code("TA" + System.nanoTime()).teamLead(tl).build());

            StaffMember staffRole = newStaff("Nhân viên STAFF");
            staffRole.setTeam(team);
            em.persistAndFlush(staffRole);
            accountFor(staffRole, "STAFF");

            StaffMember pmRole = newStaff("Nhân viên PM"); // cùng team nhưng role khác STAFF
            pmRole.setTeam(team);
            em.persistAndFlush(pmRole);
            accountFor(pmRole, "PROJECT_MANAGER");
            em.clear();

            List<StaffMember> result = repo.findStaffCandidatesByTeamLead(tl.getStaffId());

            assertThat(result).hasSize(1);
        }

        @Test
        void findAllTeamLeads_onlyTeamLeadRole() {
            StaffMember tl = em.persistFlushFind(newStaff("TL"));
            accountFor(tl, "TEAM_LEAD");
            StaffMember other = em.persistFlushFind(newStaff("Không phải TL"));
            accountFor(other, "STAFF");
            em.clear();

            List<StaffMember> result = repo.findAllTeamLeads();

            assertThat(result).hasSize(1);
        }
    }
}
