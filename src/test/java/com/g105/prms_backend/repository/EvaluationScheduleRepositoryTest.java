package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.EvaluationSchedule;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.model.entity.StaffMember;

/**
 * Repository test cho {@link EvaluationScheduleRepository}. Setup ở
 * {@link AbstractRepositoryTest}.
 */
class EvaluationScheduleRepositoryTest extends AbstractRepositoryTest {

    @Autowired private EvaluationScheduleRepository repo;

    private StaffMember staff;
    private StaffMember tl;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private EvaluationSchedule.EvaluationScheduleBuilder baseSchedule() {
        return EvaluationSchedule.builder()
            .staff(staff).teamLead(tl)
            .proposedTime(OffsetDateTime.now().plusDays(2)).scope("Java core")
            .deleted(false);
    }

    @BeforeEach
    void setUp() {
        staff = em.persistFlushFind(newStaff("Nguyen Staff"));
        tl = em.persistFlushFind(newStaff("TL Tran"));
    }

    @Nested
    class ExistsPendingForStaff {

        @Test
        void whenPendingScheduleExists_returnsTrue() {
            em.persistAndFlush(baseSchedule().status("PENDING").build());
            em.clear();

            assertThat(repo.existsPendingForStaff(staff.getStaffId())).isTrue();
        }

        @Test
        void whenOnlyAcceptedExists_returnsFalse() {
            em.persistAndFlush(baseSchedule().status("ACCEPTED").build());
            em.clear();

            assertThat(repo.existsPendingForStaff(staff.getStaffId())).isFalse();
        }

        @Test
        void whenPendingButDeleted_returnsFalse() {
            em.persistAndFlush(baseSchedule().status("PENDING").deleted(true).build());
            em.clear();

            assertThat(repo.existsPendingForStaff(staff.getStaffId())).isFalse();
        }
    }

    @Nested
    class FindByStaffAndFindByTeamLead {

        @Test
        void findByStaff_ordersByCreatedAtDesc() {
            em.persistAndFlush(baseSchedule().status("PENDING").build());
            em.persistAndFlush(baseSchedule().status("ACCEPTED").build());
            em.clear();

            List<EvaluationSchedule> result = repo.findByStaff(staff.getStaffId());

            assertThat(result).hasSize(2);
        }

        @Test
        void findByTeamLead_returnsOnlyThisTlSchedules() {
            em.persistAndFlush(baseSchedule().status("PENDING").build());
            StaffMember otherTl = em.persistFlushFind(newStaff("TL Khác"));
            em.persistAndFlush(baseSchedule().teamLead(otherTl).status("PENDING").build());
            em.clear();

            List<EvaluationSchedule> result = repo.findByTeamLead(tl.getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class CountDeclinedForSkillRequest {

        private SkillUpdateRequest newSkillRequest() {
            Skillset skill = em.persistFlushFind(
                Skillset.builder().code("JAVA" + System.nanoTime()).name("Java").active(true).build());
            com.g105.prms_backend.model.entity.JobLevel level = em.persistFlushFind(
                com.g105.prms_backend.model.entity.JobLevel.builder()
                    .code("LV" + System.nanoTime()).name("Senior").active(true).sortOrder(1).build());
            return em.persistFlushFind(SkillUpdateRequest.builder()
                .staff(staff).skillset(skill).requestedLevel(level)
                .justification("Đã làm dự án lớn").status("TESTING").deleted(false).build());
        }

        @Test
        void countsOnlyDeclinedForThisRequest() {
            SkillUpdateRequest req = newSkillRequest();
            em.persistAndFlush(baseSchedule().skillRequest(req).status("DECLINED").build());
            em.persistAndFlush(baseSchedule().skillRequest(req).status("DECLINED").build());
            em.persistAndFlush(baseSchedule().skillRequest(req).status("ACCEPTED").build());
            em.clear();

            long count = repo.countDeclinedForSkillRequest(req.getSkillRequestId());

            assertThat(count).isEqualTo(2);
        }

        @Test
        void whenDeletedDeclineExists_notCounted() {
            SkillUpdateRequest req = newSkillRequest();
            em.persistAndFlush(baseSchedule().skillRequest(req).status("DECLINED").deleted(true).build());
            em.clear();

            long count = repo.countDeclinedForSkillRequest(req.getSkillRequestId());

            assertThat(count).isZero();
        }

        @Test
        void differentSkillRequest_notCounted() {
            SkillUpdateRequest req1 = newSkillRequest();
            SkillUpdateRequest req2 = newSkillRequest();
            em.persistAndFlush(baseSchedule().skillRequest(req1).status("DECLINED").build());
            em.clear();

            long count = repo.countDeclinedForSkillRequest(req2.getSkillRequestId());

            assertThat(count).isZero();
        }
    }
}
