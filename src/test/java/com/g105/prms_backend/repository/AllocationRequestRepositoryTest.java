package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.StaffMember;

/**
 * Repository test cho {@link AllocationRequestRepository}. Setup ở
 * {@link AbstractRepositoryTest}. Áp dụng đầy đủ bài học từ 2 file trước:
 * không hard-code ID FK, luôn tạo ProjectType/dữ liệu tham chiếu thật trước.
 */
class AllocationRequestRepositoryTest extends AbstractRepositoryTest {

    @Autowired private AllocationRequestRepository repo;

    private StaffMember pm;
    private StaffMember tl;
    private Project project;

    private StaffMember newStaff(String prefix, String name) {
        return StaffMember.builder()
            .employeeCode(prefix + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private AllocationRequest.AllocationRequestBuilder baseRequest() {
        return AllocationRequest.builder()
            .project(project).requestedByPm(pm)
            .quantity(1).effortPercent(new BigDecimal("50"))
            .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(1))
            .deleted(false);
    }

    @BeforeEach
    void setUp() {
        pm = em.persistFlushFind(newStaff("PM-", "PM Nguyen"));
        tl = em.persistFlushFind(newStaff("TL-", "TL Tran"));
        ProjectType type = em.persistFlushFind(
            ProjectType.builder().code("SW" + System.nanoTime()).name("Software").active(true).build());
        project = em.persistFlushFind(
            Project.builder().projectName("Dự án X").ownerPm(pm)
                .projectTypeId(type.getProjectTypeId()).status("ACTIVE").build());
    }

    @Nested
    class FindByRequestedByPm {

        @Test
        void returnsOnlyOwnAndExcludesDeleted() {
            em.persistAndFlush(baseRequest().status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().status("SUBMITTED").deleted(true).build());
            StaffMember otherPm = em.persistFlushFind(newStaff("PM2-", "PM Khác"));
            em.persistAndFlush(baseRequest().requestedByPm(otherPm).status("SUBMITTED").build());
            em.clear();

            List<AllocationRequest> result =
                repo.findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(pm.getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindByStatusIgnoreCase {

        @Test
        void matchesRegardlessOfCase() {
            em.persistAndFlush(baseRequest().status("SUBMITTED").build());
            em.clear();

            List<AllocationRequest> result =
                repo.findByStatusIgnoreCaseAndDeletedFalseOrderByCreatedAtDesc("submitted");

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindByProject {

        @Test
        void returnsAllRequestsOfProject() {
            em.persistAndFlush(baseRequest().status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().status("REVIEWED").build());
            em.clear();

            List<AllocationRequest> result =
                repo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(project.getProjectId());

            assertThat(result).hasSize(2);
        }
    }

    @Nested
    class CountByStatus {

        @Test
        void countsCaseInsensitiveExcludingDeleted() {
            em.persistAndFlush(baseRequest().status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().status("SUBMITTED").deleted(true).build());
            em.clear();

            long count = repo.countByStatusIgnoreCaseAndDeletedFalse("SUBMITTED");

            assertThat(count).isEqualTo(2);
        }
    }

    @Nested
    class FindByRequestedStaff {

        @Test
        void returnsRequestsHoldingThisStaff() {
            StaffMember candidate = em.persistFlushFind(newStaff("STF-", "Ung Vien"));
            em.persistAndFlush(baseRequest().requestedStaff(candidate).status("REVIEWED").build());
            em.clear();

            List<AllocationRequest> result = repo.findByRequestedStaff_StaffIdAndDeletedFalse(candidate.getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindForTl {

        @Test
        void includesRequestsAssignedToThisTl() {
            em.persistAndFlush(baseRequest().reviewedByTl(tl).status("SUBMITTED").build());
            em.clear();

            List<AllocationRequest> result = repo.findForTl(tl.getStaffId(), null);

            assertThat(result).hasSize(1);
        }

        @Test
        void includesUnassignedRequestsToo() {
            em.persistAndFlush(baseRequest().status("SUBMITTED").build()); // reviewedByTl null
            em.clear();

            List<AllocationRequest> result = repo.findForTl(tl.getStaffId(), null);

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesRequestsAssignedToDifferentTl() {
            StaffMember otherTl = em.persistFlushFind(newStaff("TL2-", "TL Khác"));
            em.persistAndFlush(baseRequest().reviewedByTl(otherTl).status("SUBMITTED").build());
            em.clear();

            List<AllocationRequest> result = repo.findForTl(tl.getStaffId(), null);

            assertThat(result).isEmpty();
        }

        @Test
        void filtersByStatusCaseInsensitiveWhenProvided() {
            em.persistAndFlush(baseRequest().reviewedByTl(tl).status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().reviewedByTl(tl).status("ALLOCATED").build());
            em.clear();

            List<AllocationRequest> result = repo.findForTl(tl.getStaffId(), "submitted");

            assertThat(result).hasSize(1);
        }

        @Test
        void whenStatusNull_returnsAllStatuses() {
            em.persistAndFlush(baseRequest().reviewedByTl(tl).status("SUBMITTED").build());
            em.persistAndFlush(baseRequest().reviewedByTl(tl).status("ALLOCATED").build());
            em.clear();

            List<AllocationRequest> result = repo.findForTl(tl.getStaffId(), null);

            assertThat(result).hasSize(2);
        }
    }
}
