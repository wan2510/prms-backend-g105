package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;

/**
 * Repository test cho {@link TaskRepository}. Setup ở
 * {@link AbstractRepositoryTest}.
 */
class TaskRepositoryTest extends AbstractRepositoryTest {

    @Autowired private TaskRepository repo;

    private StaffMember staff;
    private Project project;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private Task.TaskBuilder baseTask() {
        return Task.builder()
            .project(project).assignedStaff(staff).title("Task A")
            .priority("MEDIUM").status("PENDING").deleted(false);
    }

    @BeforeEach
    void setUp() {
        StaffMember pm = em.persistFlushFind(newStaff("PM Nguyen"));
        staff = em.persistFlushFind(newStaff("Nguyen Staff"));
        ProjectType type = em.persistFlushFind(
            ProjectType.builder().code("SW" + System.nanoTime()).name("Software").active(true).build());
        project = em.persistFlushFind(
            Project.builder().projectName("Dự án X").ownerPm(pm)
                .projectTypeId(type.getProjectTypeId()).status("ACTIVE").build());
    }

    @Nested
    class FindByProject {

        @Test
        void returnsTasksOfProjectExcludingDeleted() {
            em.persistAndFlush(baseTask().build());
            em.persistAndFlush(baseTask().deleted(true).build());
            em.clear();

            List<Task> result = repo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(project.getProjectId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindByProjectOwnerPm {

        @Test
        void returnsTasksOfProjectsOwnedByThisPm() {
            em.persistAndFlush(baseTask().build());
            em.clear();

            List<Task> result = repo.findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(
                project.getOwnerPm().getStaffId());

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindByAzureWorkItemIdNotNull {

        @Test
        void returnsOnlySyncedTasks() {
            em.persistAndFlush(baseTask().azureWorkItemId(999L).build());
            em.persistAndFlush(baseTask().build()); // chưa sync
            em.clear();

            List<Task> result = repo.findByAzureWorkItemIdNotNullAndDeletedFalseOrderByUpdatedAtDesc();

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class FindPlannedWorkByStaff {

        @Test
        void requiresPlannedHoursAndBothDates() {
            em.persistAndFlush(baseTask()
                .plannedHours(new BigDecimal("8"))
                .startDate(LocalDate.of(2026, 3, 1)).dueDate(LocalDate.of(2026, 3, 10)).build());
            em.persistAndFlush(baseTask() // thiếu plannedHours -> không tính
                .startDate(LocalDate.of(2026, 3, 1)).dueDate(LocalDate.of(2026, 3, 10)).build());
            em.clear();

            List<Task> result = repo.findPlannedWorkByStaff(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesFulfilledAndCancelled() {
            em.persistAndFlush(baseTask().status("FULFILLED")
                .plannedHours(new BigDecimal("8"))
                .startDate(LocalDate.of(2026, 3, 1)).dueDate(LocalDate.of(2026, 3, 10)).build());
            em.persistAndFlush(baseTask().status("CANCELLED")
                .plannedHours(new BigDecimal("8"))
                .startDate(LocalDate.of(2026, 3, 1)).dueDate(LocalDate.of(2026, 3, 10)).build());
            em.clear();

            List<Task> result = repo.findPlannedWorkByStaff(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).isEmpty();
        }

        @Test
        void stillIncludesSubmitted() {
            em.persistAndFlush(baseTask().status("SUBMITTED")
                .plannedHours(new BigDecimal("8"))
                .startDate(LocalDate.of(2026, 3, 1)).dueDate(LocalDate.of(2026, 3, 10)).build());
            em.clear();

            List<Task> result = repo.findPlannedWorkByStaff(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesNonOverlappingRange() {
            em.persistAndFlush(baseTask()
                .plannedHours(new BigDecimal("8"))
                .startDate(LocalDate.of(2026, 1, 1)).dueDate(LocalDate.of(2026, 1, 10)).build());
            em.clear();

            List<Task> result = repo.findPlannedWorkByStaff(
                staff.getStaffId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

            assertThat(result).isEmpty();
        }
    }
}
