package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;

/**
 * Repository test cho {@link ConflictCaseRepository}. Setup Testcontainers +
 * nạp schema thật đã chuyển hết sang {@link AbstractRepositoryTest} — xem
 * Javadoc ở đó để biết lý do không dùng {@code ddl-auto} như bình thường.
 */
class ConflictCaseRepositoryTest extends AbstractRepositoryTest {

    @Autowired private ConflictCaseRepository conflictCaseRepo;

    private StaffMember pm;
    private StaffMember tl;
    private StaffMember affectedStaff;
    private Project pmProject;
    private ConflictCase conflictOfAffectedStaff;

    private StaffMember newStaff(String code, String name) {
        return StaffMember.builder()
            .employeeCode(code).fullName(name).contractType("FULL_TIME").status("ACTIVE")
            .activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    @BeforeEach
    void setUp() {
        pm = em.persistFlushFind(newStaff("PM01", "PM Nguyen"));

        tl = em.persistFlushFind(newStaff("TL01", "TL Tran"));
        Team team = em.persistFlushFind(
            Team.builder().teamName("Team Alpha").code("ALPHA").teamLead(tl).build());
        tl.setTeam(team);
        em.persistAndFlush(tl);

        affectedStaff = newStaff("STF01", "Nguyen Bi Anh Huong");
        affectedStaff.setTeam(team);
        affectedStaff = em.persistFlushFind(affectedStaff);

        // Project.prePersist() tự gán projectTypeId=1 nếu để trống -> schema
        // thật CÓ khoá ngoại thật (fk_project_type) yêu cầu dòng project_type_id=1
        // phải tồn tại từ trước, dù code Java chỉ lưu số nguyên thô (không qua
        // @ManyToOne) khiến ban đầu tưởng nhầm là không có ràng buộc DB.
        // Không dựa vào việc prePersist() tự gán projectTypeId=1 -> giá trị
        // IDENTITY của SQL Server KHÔNG rollback theo transaction, nên chỉ
        // đúng ở test đầu tiên trong class; từ test thứ 2 trở đi ID thật sẽ là
        // 2, 3, 4... (dù dòng trước đã bị rollback). Phải lấy đúng ID thật vừa
        // sinh ra rồi gán tường minh, không phó mặc cho fallback cứng của entity.
        ProjectType projectType = em.persistFlushFind(
            ProjectType.builder().code("SOFTWARE").name("Software").active(true).build());

        pmProject = em.persistFlushFind(
            Project.builder().projectName("Dự án Alpha").ownerPm(pm)
                .projectTypeId(projectType.getProjectTypeId()).status("ACTIVE").build());

        Assignment assignment = Assignment.builder()
            .staff(affectedStaff).project(pmProject)
            .allocationPercent(new BigDecimal("80"))
            .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(1))
            .status("CONFIRMED").azureSyncStatus("PENDING").deleted(false)
            .build();
        em.persistAndFlush(assignment);

        conflictOfAffectedStaff = ConflictCase.builder()
            .staff(affectedStaff).conflictType("OVER_ALLOCATION").status("DETECTED")
            .build();
        em.persistAndFlush(conflictOfAffectedStaff);

        em.clear(); // buộc các query sau đọc lại từ DB, không dùng cache 1st-level
    }

    @Nested
    class FindByPmStaffId {

        @Test
        void whenStaffAssignedToPmProject_returnsConflict() {
            List<ConflictCase> result = conflictCaseRepo.findByPmStaffId(pm.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .contains(conflictOfAffectedStaff.getConflictCaseId());
        }

        @Test
        void whenDifferentPm_doesNotReturnConflict() {
            StaffMember otherPm = em.persistFlushFind(newStaff("PM02", "PM Khác"));

            List<ConflictCase> result = conflictCaseRepo.findByPmStaffId(otherPm.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .doesNotContain(conflictOfAffectedStaff.getConflictCaseId());
        }

        @Test
        void whenAssignmentDeleted_excludedFromResult() {
            StaffMember otherStaff = em.persistFlushFind(newStaff("STF02", "Nhan Vien Khac"));
            Assignment deletedAssignment = Assignment.builder()
                .staff(otherStaff).project(pmProject)
                .allocationPercent(new BigDecimal("50"))
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(1))
                .status("CONFIRMED").azureSyncStatus("PENDING").deleted(true) // đã xoá mềm
                .build();
            em.persistAndFlush(deletedAssignment);
            ConflictCase conflictOfOtherStaff = ConflictCase.builder()
                .staff(otherStaff).conflictType("OVER_ALLOCATION").status("DETECTED").build();
            em.persistAndFlush(conflictOfOtherStaff);
            em.clear();

            List<ConflictCase> result = conflictCaseRepo.findByPmStaffId(pm.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .doesNotContain(conflictOfOtherStaff.getConflictCaseId());
        }

        @Test
        void whenStaffHasMultipleAssignmentsInSamePmProjects_resultNotDuplicated() {
            // Cùng affectedStaff, thêm 1 assignment thứ 2 vào CÙNG dự án của PM ->
            // JOIN sẽ nhân bản nếu thiếu DISTINCT trong query.
            Assignment secondAssignment = Assignment.builder()
                .staff(affectedStaff).project(pmProject)
                .allocationPercent(new BigDecimal("30"))
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(2))
                .status("CONFIRMED").azureSyncStatus("PENDING").deleted(false)
                .build();
            em.persistAndFlush(secondAssignment);
            em.clear();

            List<ConflictCase> result = conflictCaseRepo.findByPmStaffId(pm.getStaffId());

            long occurrences = result.stream()
                .filter(c -> c.getConflictCaseId().equals(conflictOfAffectedStaff.getConflictCaseId()))
                .count();
            assertThat(occurrences).isEqualTo(1);
        }
    }

    @Nested
    class FindByTeamLeadStaffId {

        @Test
        void whenStaffInTeam_returnsConflict() {
            List<ConflictCase> result = conflictCaseRepo.findByTeamLeadStaffId(tl.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .contains(conflictOfAffectedStaff.getConflictCaseId());
        }

        @Test
        void whenStaffNotInAnyTeamOfThisTl_excluded() {
            StaffMember otherTl = em.persistFlushFind(newStaff("TL02", "TL Khác"));
            Team otherTeam = em.persistFlushFind(
                Team.builder().teamName("Team Beta").code("BETA").teamLead(otherTl).build());
            otherTl.setTeam(otherTeam);
            em.persistAndFlush(otherTl);

            StaffMember staffInOtherTeam = newStaff("STF03", "Staff Team Khac");
            staffInOtherTeam.setTeam(otherTeam);
            staffInOtherTeam = em.persistFlushFind(staffInOtherTeam);
            ConflictCase conflictInOtherTeam = ConflictCase.builder()
                .staff(staffInOtherTeam).conflictType("OVER_ALLOCATION").status("DETECTED").build();
            em.persistAndFlush(conflictInOtherTeam);
            em.clear();

            List<ConflictCase> result = conflictCaseRepo.findByTeamLeadStaffId(tl.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .doesNotContain(conflictInOtherTeam.getConflictCaseId());
        }

        @Test
        void whenStaffHasNoTeam_excludedFromAnyTlResult() {
            StaffMember noTeamStaff = em.persistFlushFind(newStaff("STF04", "Chua Co Team"));
            ConflictCase conflictNoTeam = ConflictCase.builder()
                .staff(noTeamStaff).conflictType("OVER_ALLOCATION").status("DETECTED").build();
            em.persistAndFlush(conflictNoTeam);
            em.clear();

            List<ConflictCase> result = conflictCaseRepo.findByTeamLeadStaffId(tl.getStaffId());

            assertThat(result).extracting(ConflictCase::getConflictCaseId)
                .doesNotContain(conflictNoTeam.getConflictCaseId());
        }
    }
}
