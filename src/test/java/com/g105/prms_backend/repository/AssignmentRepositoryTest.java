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
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;

/**
 * Repository test cho {@link AssignmentRepository} (entity {@code Assignment}
 * ánh xạ bảng thật {@code allocation}). Setup Testcontainers + schema thật ở
 * {@link AbstractRepositoryTest} — xem Javadoc ở đó.
 *
 * <p><b>Ghi nhớ áp dụng từ ConflictCaseRepositoryTest:</b> KHÔNG dựa vào
 * {@code Project.prePersist()} tự gán {@code projectTypeId=1} — giá trị
 * IDENTITY không rollback theo transaction test nên chỉ đúng ở lần chạy đầu
 * tiên. Luôn tạo {@link ProjectType} trước, đọc lại ID thật, gán tường minh.
 */
class AssignmentRepositoryTest extends AbstractRepositoryTest {

    @Autowired private AssignmentRepository assignmentRepo;

    private StaffMember staff;
    private Project project;

    private StaffMember newStaff(String code, String name) {
        return StaffMember.builder()
            .employeeCode(code).fullName(name).contractType("FULL_TIME").status("ACTIVE")
            .activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private Assignment.AssignmentBuilder baseAssignment() {
        return Assignment.builder()
            .staff(staff).project(project)
            .allocationPercent(new BigDecimal("50"))
            .startDate(LocalDate.now().minusDays(10)).endDate(LocalDate.now().plusMonths(1))
            .azureSyncStatus("PENDING").deleted(false);
    }

    @BeforeEach
    void setUp() {
        staff = em.persistFlushFind(newStaff("EMP-A" + System.nanoTime(), "Nguyen Van A"));
        ProjectType type = em.persistFlushFind(
            ProjectType.builder().code("SW" + System.nanoTime()).name("Software").active(true).build());
        StaffMember pm = em.persistFlushFind(newStaff("PM-" + System.nanoTime(), "PM Tran"));
        project = em.persistFlushFind(
            Project.builder().projectName("Dự án X").ownerPm(pm)
                .projectTypeId(type.getProjectTypeId()).status("ACTIVE").build());
    }

    /**
     * allocationRequestId có khoá ngoại thật (fk_alloc_request) -> không được
     * gán số giả như 1L (bug đã gặp ở ConflictCaseRepositoryTest với
     * projectTypeId). Phải tạo AllocationRequest thật rồi lấy đúng ID.
     */
    private Long newAllocationRequest() {
        AllocationRequest req = AllocationRequest.builder()
            .project(project).requestedByPm(project.getOwnerPm())
            .quantity(1).effortPercent(new BigDecimal("50"))
            .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(1))
            .status("PENDING").deleted(false)
            .build();
        return em.persistFlushFind(req).getId();
    }

    @Nested
    class FindActiveByStaff {

        @Test
        void includesConfirmedAndActive_excludesProposed() {
            em.persistAndFlush(baseAssignment().status("CONFIRMED").build());
            em.persistAndFlush(baseAssignment().status("ACTIVE").build());
            em.persistAndFlush(baseAssignment().status("PROPOSED").build());
            em.clear();

            List<Assignment> result = assignmentRepo.findActiveByStaff(staff.getStaffId());

            assertThat(result).hasSize(2);
            assertThat(result).extracting(Assignment::getStatus).containsExactlyInAnyOrder("CONFIRMED", "ACTIVE");
        }

        @Test
        void excludesDeleted() {
            em.persistAndFlush(baseAssignment().status("CONFIRMED").deleted(true).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findActiveByStaff(staff.getStaffId());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class SumAllocationByStaff {

        @Test
        void sumsOnlyConfirmedAndActive() {
            em.persistAndFlush(baseAssignment().status("CONFIRMED").allocationPercent(new BigDecimal("40")).build());
            em.persistAndFlush(baseAssignment().status("ACTIVE").allocationPercent(new BigDecimal("30")).build());
            em.persistAndFlush(baseAssignment().status("PROPOSED").allocationPercent(new BigDecimal("100")).build());
            em.clear();

            BigDecimal result = assignmentRepo.sumAllocationByStaff(staff.getStaffId());

            assertThat(result).isEqualByComparingTo("70");
        }

        @Test
        void whenNoAssignments_returnsZeroNotNull() {
            BigDecimal result = assignmentRepo.sumAllocationByStaff(staff.getStaffId());

            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Nested
    class FindFutureActiveByStaff {

        @Test
        void includesProposedToo() {
            em.persistAndFlush(baseAssignment().status("PROPOSED").build());
            em.clear();

            List<Assignment> result = assignmentRepo.findFutureActiveByStaff(staff.getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindAllByStaffOrderByStartDateDesc {

        @Test
        void ordersByStartDateDescending() {
            em.persistAndFlush(baseAssignment().status("COMPLETED")
                .startDate(LocalDate.now().minusMonths(2)).endDate(LocalDate.now().minusMonths(1)).build());
            em.persistAndFlush(baseAssignment().status("CONFIRMED")
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusMonths(1)).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findAllByStaffOrderByStartDateDesc(staff.getStaffId());

            assertThat(result).hasSize(2);
            assertThat(result.get(0).getStartDate()).isAfter(result.get(1).getStartDate());
        }

        @Test
        void excludesDeletedEvenWithNoStatusFilter() {
            em.persistAndFlush(baseAssignment().status("CANCELLED").deleted(true).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findAllByStaffOrderByStartDateDesc(staff.getStaffId());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindTaskAssignableByProject {

        @Test
        void requiresAllocationRequestIdNotNull() {
            Assignment withRequest = baseAssignment().status("CONFIRMED").allocationRequestId(newAllocationRequest()).build();
            Assignment withoutRequest = baseAssignment().status("CONFIRMED").build(); // allocationRequestId null
            em.persistAndFlush(withRequest);
            em.persistAndFlush(withoutRequest);
            em.clear();

            List<Assignment> result = assignmentRepo.findTaskAssignableByProject(project.getProjectId());

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesProposedStatus() {
            em.persistAndFlush(baseAssignment().status("PROPOSED").allocationRequestId(newAllocationRequest()).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findTaskAssignableByProject(project.getProjectId());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class ExistsTaskAssignableByProjectAndStaff {

        @Test
        void whenMatchingAssignmentExists_returnsTrue() {
            em.persistAndFlush(baseAssignment().status("ACTIVE").allocationRequestId(newAllocationRequest()).build());
            em.clear();

            boolean result = assignmentRepo.existsTaskAssignableByProjectAndStaff(
                project.getProjectId(), staff.getStaffId());

            assertThat(result).isTrue();
        }

        @Test
        void whenNoMatch_returnsFalse() {
            boolean result = assignmentRepo.existsTaskAssignableByProjectAndStaff(
                project.getProjectId(), staff.getStaffId());

            assertThat(result).isFalse();
        }
    }

    @Nested
    class FindReservationsByStaffInRange {

        @Test
        void findsOverlappingRange() {
            em.persistAndFlush(baseAssignment().status("CONFIRMED").allocationRequestId(newAllocationRequest())
                .startDate(LocalDate.of(2026, 3, 1)).endDate(LocalDate.of(2026, 3, 31)).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findReservationsByStaffInRange(
                staff.getStaffId(), LocalDate.of(2026, 3, 15), LocalDate.of(2026, 4, 15));

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesNonOverlappingRange() {
            em.persistAndFlush(baseAssignment().status("CONFIRMED").allocationRequestId(newAllocationRequest())
                .startDate(LocalDate.of(2026, 1, 1)).endDate(LocalDate.of(2026, 1, 31)).build());
            em.clear();

            List<Assignment> result = assignmentRepo.findReservationsByStaffInRange(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class ReleaseAllocationsByTask {

        @Test
        void closesConfirmedAndActiveAllocationsForTask() {
            Task task = em.persistFlushFind(Task.builder()
                .project(project).title("Task A").priority("MEDIUM").status("PENDING").deleted(false).build());

            Assignment a1 = em.persistFlushFind(baseAssignment().status("CONFIRMED").build());
            // Assignment KHÔNG map cột task_id qua JPA (ghi rõ trong Javadoc gốc của
            // repository) -> phải set trực tiếp bằng native query.
            em.getEntityManager()
                .createNativeQuery("UPDATE allocation SET task_id = :taskId WHERE allocation_id = :allocId")
                .setParameter("taskId", task.getTaskId())
                .setParameter("allocId", a1.getAssignmentId())
                .executeUpdate();
            em.clear();

            int updated = assignmentRepo.releaseAllocationsByTask(task.getTaskId());

            assertThat(updated).isEqualTo(1);
            Assignment reloaded = em.find(Assignment.class, a1.getAssignmentId());
            assertThat(reloaded.getStatus()).isEqualTo("COMPLETED");
        }

        @Test
        void whenTaskHasNoAssignments_returnsZero() {
            Task task = em.persistFlushFind(Task.builder()
                .project(project).title("Task B").priority("MEDIUM").status("PENDING").deleted(false).build());

            int updated = assignmentRepo.releaseAllocationsByTask(task.getTaskId());

            assertThat(updated).isZero();
        }
    }
}
