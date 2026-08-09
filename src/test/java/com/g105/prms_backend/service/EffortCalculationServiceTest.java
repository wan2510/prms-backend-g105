package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.g105.prms_backend.model.dto.effort.EffortInterval;
import com.g105.prms_backend.model.dto.effort.EffortSegmentDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.TaskRepository;

/**
 * Unit test cho {@link EffortCalculationService} — trung tâm tính toán mức
 * chiếm dụng nguồn lực theo ngày (thuật toán quét trục thời gian). Đây là
 * service có công thức toán học nhiều nhất trong hệ thống, nên test tập trung
 * xác nhận ĐÚNG công thức và các trường hợp biên (chia 0, âm, rỗng), thay vì
 * chỉ test luồng gọi như các service CRUD thông thường.
 *
 * <p>{@code workingDays.countWorkingDays(...)} được mock đơn giản (trả về số
 * cố định) ở hầu hết test vì logic ngày lễ/cuối tuần thuộc về
 * {@code WorkingDayServiceTest} riêng — ở đây chỉ cần biết "có ngày công hay
 * không" để xác nhận đúng nhánh lọc đoạn rỗng.
 */
@ExtendWith(MockitoExtension.class)
class EffortCalculationServiceTest {

    @Mock private TaskRepository taskRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private WorkingDayService workingDays;

    private EffortCalculationService service;

    @BeforeEach
    void setUp() {
        service = new EffortCalculationService(taskRepo, assignmentRepo, workingDays);
    }

    @Nested
    class EffortPercentOf {

        @Test
        void whenPlannedHoursNull_returnsZero() {
            BigDecimal result = service.effortPercentOf(null, LocalDate.now(), LocalDate.now());
            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void whenPlannedHoursZeroOrNegative_returnsZero() {
            assertThat(service.effortPercentOf(BigDecimal.ZERO, LocalDate.now(), LocalDate.now()))
                .isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(service.effortPercentOf(new BigDecimal("-5"), LocalDate.now(), LocalDate.now()))
                .isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void whenNoWorkingDaysInRange_returnsZero() {
            LocalDate start = LocalDate.of(2026, 2, 1);
            LocalDate due = LocalDate.of(2026, 2, 5);
            when(workingDays.countWorkingDays(start, due)).thenReturn(0);

            BigDecimal result = service.effortPercentOf(new BigDecimal("40"), start, due);

            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void whenValid_appliesFormulaHoursOverWorkingDaysTimes8() {
            // 40 giờ / (5 ngày công * 8h) * 100 = 100%
            LocalDate start = LocalDate.of(2026, 2, 1);
            LocalDate due = LocalDate.of(2026, 2, 5);
            when(workingDays.countWorkingDays(start, due)).thenReturn(5);

            BigDecimal result = service.effortPercentOf(new BigDecimal("40"), start, due);

            assertThat(result).isEqualByComparingTo(new BigDecimal("100.0000"));
        }

        @Test
        void whenValid_partialEffort() {
            // 20 giờ / (5 ngày * 8h) * 100 = 50%
            LocalDate start = LocalDate.of(2026, 2, 1);
            LocalDate due = LocalDate.of(2026, 2, 5);
            when(workingDays.countWorkingDays(start, due)).thenReturn(5);

            BigDecimal result = service.effortPercentOf(new BigDecimal("20"), start, due);

            assertThat(result).isEqualByComparingTo(new BigDecimal("50.0000"));
        }
    }

    @Nested
    class ForDisplay {

        @Test
        void whenNull_returnsNull() {
            assertThat(service.forDisplay(null)).isNull();
        }

        @Test
        void roundsToTwoDecimalPlaces() {
            BigDecimal result = service.forDisplay(new BigDecimal("33.3456"));
            assertThat(result).isEqualByComparingTo(new BigDecimal("33.35"));
        }
    }

    @Nested
    class PlannedWorkIntervals {

        @Test
        void excludesTasksWithZeroOrNegativeRate() {
            // plannedHours null -> effortPercentOf trả 0 -> bị lọc khỏi kết quả.
            Task noHours = Task.builder()
                .taskId(1L).title("Task A")
                .startDate(LocalDate.of(2026, 2, 1)).dueDate(LocalDate.of(2026, 2, 5))
                .plannedHours(null)
                .build();
            when(taskRepo.findPlannedWorkByStaff(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(noHours));

            List<EffortInterval> result = service.plannedWorkIntervals(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).isEmpty();
        }

        @Test
        void mapsFieldsCorrectlyForValidTask() {
            Project p = Project.builder().projectId(100L).projectName("Dự án X").build();
            Task task = Task.builder()
                .taskId(1L).title("Task A").project(p)
                .startDate(LocalDate.of(2026, 2, 1)).dueDate(LocalDate.of(2026, 2, 5))
                .plannedHours(new BigDecimal("40"))
                .build();
            when(taskRepo.findPlannedWorkByStaff(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(task));
            when(workingDays.countWorkingDays(task.getStartDate(), task.getDueDate())).thenReturn(5);

            List<EffortInterval> result = service.plannedWorkIntervals(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).hasSize(1);
            EffortInterval interval = result.get(0);
            assertThat(interval.kind()).isEqualTo(EffortInterval.KIND_PLANNED_WORK);
            assertThat(interval.sourceId()).isEqualTo(1L);
            assertThat(interval.label()).isEqualTo("Task A");
            assertThat(interval.projectId()).isEqualTo(100L);
            assertThat(interval.percentPerDay()).isEqualByComparingTo(new BigDecimal("100.0000"));
        }
    }

    @Nested
    class ReservationIntervals {

        @Test
        void excludesAssignmentsWithNullOrNonPositiveRate() {
            Assignment noRate = Assignment.builder()
                .assignmentId(1L).allocationPercent(null)
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 2, 28))
                .build();
            when(assignmentRepo.findReservationsByStaffInRange(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(noRate));

            List<EffortInterval> result = service.reservationIntervals(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).isEmpty();
        }

        @Test
        void mapsFieldsCorrectlyForValidAssignment() {
            Project p = Project.builder().projectId(200L).projectName("Dự án Y").build();
            Assignment a = Assignment.builder()
                .assignmentId(5L).project(p)
                .allocationPercent(new BigDecimal("60"))
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 2, 28))
                .build();
            when(assignmentRepo.findReservationsByStaffInRange(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(a));

            List<EffortInterval> result = service.reservationIntervals(
                1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).hasSize(1);
            assertThat(result.get(0).kind()).isEqualTo(EffortInterval.KIND_RESERVATION);
            assertThat(result.get(0).percentPerDay()).isEqualByComparingTo(new BigDecimal("60.0000"));
        }
    }

    @Nested
    class ToSegments {

        @Test
        void whenNoIntervals_returnsEmpty() {
            // intervals rỗng -> boundaries() trả về danh sách mốc rỗng ngay từ đầu
            // -> vòng lặp tính đoạn không chạy -> workingDays không hề được gọi.
            List<EffortSegmentDto> result = service.toSegments(
                Collections.emptyList(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

            assertThat(result).isEmpty();
        }

        @Test
        void singleIntervalProducesOneSegmentWithConstantValue() {
            EffortInterval interval = new EffortInterval(
                EffortInterval.KIND_PLANNED_WORK, 1L, "Task A", 100L, "Dự án X",
                new BigDecimal("50"), LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 10));
            when(workingDays.countWorkingDays(any(), any())).thenReturn(5);

            List<EffortSegmentDto> result = service.toSegments(
                List.of(interval), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).hasSize(1);
            assertThat(result.get(0).percent()).isEqualByComparingTo("50");
            assertThat(result.get(0).fromDate()).isEqualTo(LocalDate.of(2026, 2, 1));
            assertThat(result.get(0).toDate()).isEqualTo(LocalDate.of(2026, 2, 10));
        }

        @Test
        void twoOverlappingIntervalsSumOnOverlapSegment() {
            // A: 1/2 -> 1/10 @30%, B: 1/5 -> 1/15 @20% -> đoạn 5-10 phải là 50%.
            EffortInterval a = new EffortInterval(
                EffortInterval.KIND_PLANNED_WORK, 1L, "A", 100L, "P",
                new BigDecimal("30"), LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 10));
            EffortInterval b = new EffortInterval(
                EffortInterval.KIND_PLANNED_WORK, 2L, "B", 100L, "P",
                new BigDecimal("20"), LocalDate.of(2026, 2, 5), LocalDate.of(2026, 2, 15));
            when(workingDays.countWorkingDays(any(), any())).thenReturn(3);

            List<EffortSegmentDto> result = service.toSegments(
                List.of(a, b), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            // 3 đoạn: [1-4]@30%, [5-10]@50%, [11-15]@20%
            assertThat(result).hasSize(3);
            assertThat(result.get(1).percent()).isEqualByComparingTo("50");
        }

        @Test
        void segmentWithNoWorkingDaysIsExcluded() {
            EffortInterval interval = new EffortInterval(
                EffortInterval.KIND_PLANNED_WORK, 1L, "Task cuối tuần", 100L, "P",
                new BigDecimal("50"), LocalDate.of(2026, 2, 7), LocalDate.of(2026, 2, 8)); // Sat-Sun
            when(workingDays.countWorkingDays(any(), any())).thenReturn(0);

            List<EffortSegmentDto> result = service.toSegments(
                List.of(interval), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class PeakAndThreshold {

        @Test
        void peakOf_emptyList_returnsZero() {
            assertThat(service.peakOf(Collections.emptyList())).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void peakOf_returnsMaxPercent() {
            List<EffortSegmentDto> segments = List.of(
                new EffortSegmentDto(LocalDate.now(), LocalDate.now(), new BigDecimal("30"), 5),
                new EffortSegmentDto(LocalDate.now(), LocalDate.now(), new BigDecimal("90"), 5),
                new EffortSegmentDto(LocalDate.now(), LocalDate.now(), new BigDecimal("60"), 5));

            assertThat(service.peakOf(segments)).isEqualByComparingTo("90");
        }

        @Test
        void segmentsAbove_filtersStrictlyGreaterThanThreshold() {
            List<EffortSegmentDto> segments = List.of(
                new EffortSegmentDto(LocalDate.now(), LocalDate.now(), new BigDecimal("100"), 5), // == ngưỡng, không tính
                new EffortSegmentDto(LocalDate.now(), LocalDate.now(), new BigDecimal("120"), 5)); // > ngưỡng

            List<EffortSegmentDto> result = service.segmentsAbove(segments, EffortCalculationService.FULL_CAPACITY);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).percent()).isEqualByComparingTo("120");
        }
    }

    @Nested
    class TimelineOf {

        @Test
        void whenNoData_returnsEmptyTimelineWithZeroPeaks() {
            StaffMember staff = StaffMember.builder().staffId(1).fullName("Nguyen A").build();
            when(taskRepo.findPlannedWorkByStaff(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(Collections.emptyList());
            when(assignmentRepo.findReservationsByStaffInRange(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(Collections.emptyList());

            StaffEffortTimelineDto dto = service.timelineOf(staff, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

            assertThat(dto.getStaffId()).isEqualTo(1);
            assertThat(dto.getFullName()).isEqualTo("Nguyen A");
            assertThat(dto.getPeakReservedPercent()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(dto.getPeakPlannedPercent()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(dto.getReservationConflicts()).isEmpty();
            assertThat(dto.getWorkloadConflicts()).isEmpty();
        }

        @Test
        void reservationOver100Percent_flaggedAsReservationConflict() {
            StaffMember staff = StaffMember.builder().staffId(1).fullName("Nguyen A").build();
            LocalDate from = LocalDate.of(2026, 1, 1);
            LocalDate to = LocalDate.of(2026, 12, 31);

            Project p1 = Project.builder().projectId(10L).projectName("P1").build();
            Project p2 = Project.builder().projectId(20L).projectName("P2").build();
            Assignment r1 = Assignment.builder().assignmentId(1L).project(p1)
                .allocationPercent(new BigDecimal("70"))
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 2, 28)).build();
            Assignment r2 = Assignment.builder().assignmentId(2L).project(p2)
                .allocationPercent(new BigDecimal("50"))
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 2, 28)).build();

            when(taskRepo.findPlannedWorkByStaff(1, from, to)).thenReturn(Collections.emptyList());
            when(assignmentRepo.findReservationsByStaffInRange(1, from, to)).thenReturn(List.of(r1, r2));
            when(workingDays.countWorkingDays(any(), any())).thenReturn(5);

            StaffEffortTimelineDto dto = service.timelineOf(staff, from, to);

            // 70% + 50% = 120% > 100% -> phải có reservation conflict.
            assertThat(dto.getPeakReservedPercent()).isEqualByComparingTo("120");
            assertThat(dto.getReservationConflicts()).isNotEmpty();
        }

        @Test
        void workloadExceedsReservationForSameProject_flaggedAsWorkloadConflict() {
            StaffMember staff = StaffMember.builder().staffId(1).fullName("Nguyen A").build();
            LocalDate from = LocalDate.of(2026, 1, 1);
            LocalDate to = LocalDate.of(2026, 12, 31);

            Project p = Project.builder().projectId(100L).projectName("Dự án X").build();
            // Giữ chỗ (reserved) chỉ 30%, nhưng task giao tới 80% -> PM giao quá phần được duyệt.
            Assignment reservation = Assignment.builder().assignmentId(1L).project(p)
                .allocationPercent(new BigDecimal("30"))
                .startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 2, 28)).build();
            Task task = Task.builder().taskId(1L).title("Task nặng").project(p)
                .plannedHours(new BigDecimal("32")) // 32h / (4 ngày * 8h) * 100 = 100%
                .startDate(LocalDate.of(2026, 2, 1)).dueDate(LocalDate.of(2026, 2, 28)).build();

            when(taskRepo.findPlannedWorkByStaff(1, from, to)).thenReturn(List.of(task));
            when(assignmentRepo.findReservationsByStaffInRange(1, from, to)).thenReturn(List.of(reservation));
            when(workingDays.countWorkingDays(any(), any())).thenReturn(4);

            StaffEffortTimelineDto dto = service.timelineOf(staff, from, to);

            assertThat(dto.getWorkloadConflicts()).isNotEmpty();
            assertThat(dto.getWorkloadConflicts().get(0).getProjectId()).isEqualTo(100L);
        }
    }
}
