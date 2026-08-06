package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.effort.EffortInterval;
import com.g105.prms_backend.model.dto.effort.EffortSegmentDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.TaskRepository;

import lombok.RequiredArgsConstructor;

/**
 * Tính mức chiếm dụng nguồn lực của nhân sự theo từng ngày.
 *
 * <p>Nguyên tắc nền: %Allocation KHÔNG phải một con số cố định gắn với nhân sự, mà
 * là giá trị thay đổi theo ngày, phụ thuộc vào những gì đang diễn ra trong ngày đó.
 * Mỗi cặp nhân sự – task có một mức effort riêng, tính từ tổng giờ kế hoạch chia
 * đều cho các ngày công của task:
 *
 * <pre>
 *   b       = số ngày công trong [start_date, due_date]
 *   effort  = planned_hours / (b * 8) * 100   (phần trăm mỗi ngày công)
 * </pre>
 *
 * <p>Mức tải của nhân sự trong một ngày là TỔNG effort của mọi task đang hiệu lực
 * trong ngày đó. Vì các task bắt đầu và kết thúc lệch nhau nên con số này thay đổi
 * liên tục theo thời gian.
 *
 * <h3>Hai chuỗi số tách bạch</h3>
 * Service cung cấp hai chuỗi và cố ý KHÔNG gộp chúng:
 * <ul>
 *   <li><b>Reserved Capacity</b> — phần năng lực Project Manager đã giữ chỗ qua
 *       luồng yêu cầu nguồn lực và đã được duyệt. Trả lời câu hỏi "còn nhận thêm
 *       dự án được không", và là căn cứ để chặn khi Department Lead chọn ứng viên.</li>
 *   <li><b>Planned Effort</b> — khối lượng công việc thực sự đã lập kế hoạch, tính
 *       từ giờ kế hoạch của các task. Trả lời câu hỏi "người này đang bận bao
 *       nhiêu", và là con số đúng cho chỉ số mức sử dụng nguồn lực.</li>
 * </ul>
 * Giữ chỗ 80% nhưng task mới dùng 20% là chuyện hoàn toàn bình thường; nếu gộp hai
 * con số này lại thì báo cáo sẽ nói người đó bận 80% trong khi thực tế chỉ 20%.
 *
 * <h3>Vì sao không lưu effort theo từng ngày</h3>
 * Một bảng "effort mỗi ngày" sẽ sinh hàng trăm dòng cho mỗi nhân sự và phải ghi lại
 * toàn bộ mỗi khi PM đổi hạn một task — nguồn gốc kinh điển của dữ liệu lệch. Ở đây
 * effort là giá trị TÍNH RA: hệ thống chỉ lưu giờ kế hoạch cùng khoảng ngày, còn
 * mức tải theo thời gian được dựng lại khi cần bằng cách cắt trục thời gian tại các
 * mốc bắt đầu/kết thúc. Số đoạn kết quả bằng số lần có task đổi trạng thái hiệu lực
 * chứ không bằng số ngày, nên rẻ hơn nhiều lần.
 */
@Service
@RequiredArgsConstructor
public class EffortCalculationService {

    /** Trần công suất của một người: 100% một ngày công. */
    public static final BigDecimal FULL_CAPACITY = new BigDecimal("100");

    /**
     * Cửa sổ mặc định khi bên gọi không có khoảng thời gian cụ thể (kho nguồn lực,
     * bảng điều khiển, phân tích xung đột). Peak được lấy trên [hôm nay, hôm nay + N]
     * thay vì cộng dồn vô thời hạn như cách tính cũ — nhờ vậy một người từng quá tải
     * năm ngoái nhưng nay đã rảnh sẽ hiện đúng là rảnh.
     */
    public static final int DEFAULT_HORIZON_DAYS = 90;

    /** Nhân sự chưa có việc nào trong cửa sổ đang xét. */
    public static final String STATUS_AVAILABLE = "available";
    /** Có việc nhưng đỉnh tải chưa vượt trần. */
    public static final String STATUS_ALLOCATED = "allocated";
    /** Đỉnh tải vượt trần — nguồn sinh conflict case. */
    public static final String STATUS_OVER = "over";

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    /**
     * Giữ 4 chữ số thập phân ở tầng tính toán. Nếu làm tròn về 2 chữ số ngay tại
     * từng effort rồi mới cộng thì ba task 33,34% sẽ ra 100,02% và bị báo vượt trần
     * oan. Việc làm tròn về 2 chữ số chỉ nên làm ở tầng hiển thị.
     */
    private static final int SCALE = 4;

    private final TaskRepository taskRepo;
    private final AssignmentRepository assignmentRepo;
    private final WorkingDayService workingDays;

    /**
     * Ngưỡng coi là quá tải. Đọc từ cấu hình tại ĐÚNG MỘT NƠI trong toàn hệ thống;
     * các service khác hỏi qua {@link #overAllocationThreshold()} chứ không tự đọc
     * lại, để không xảy ra cảnh hai màn hình dùng hai ngưỡng khác nhau.
     */
    @Value("${conflict.over-allocation-threshold:100}")
    private int overAllocationThresholdPercent;

    /** Ngưỡng quá tải hiện hành, đơn vị phần trăm. */
    public BigDecimal overAllocationThreshold() {
        return BigDecimal.valueOf(overAllocationThresholdPercent);
    }

    // ── công thức gốc ───────────────────────────────────────────────────

    /**
     * Effort mỗi ngày của một cặp nhân sự – task.
     *
     * @param plannedHours tổng giờ kế hoạch của task cho người đó
     * @param startDate    ngày bắt đầu task
     * @param dueDate      ngày kết thúc task
     * @return phần trăm chiếm dụng mỗi ngày công; 0 khi thiếu dữ liệu hoặc khoảng
     *         ngày không chứa ngày công nào (ví dụ task rơi trọn vào cuối tuần)
     */
    public BigDecimal effortPercentOf(BigDecimal plannedHours, LocalDate startDate, LocalDate dueDate) {
        if (plannedHours == null || plannedHours.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        int b = workingDays.countWorkingDays(startDate, dueDate);
        if (b == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal denominator = BigDecimal.valueOf((long) b * WorkingDayService.STANDARD_HOURS_PER_DAY);
        return plannedHours.multiply(HUNDRED).divide(denominator, SCALE, RoundingMode.HALF_UP);
    }

    /** Tiện ích cho tầng hiển thị: cùng giá trị nhưng làm tròn 2 chữ số. */
    public BigDecimal forDisplay(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    // ── nguồn dữ liệu ───────────────────────────────────────────────────

    /**
     * Khối lượng công việc đã lập kế hoạch của nhân sự, lấy từ các task còn hiệu
     * lực giao nhau với khoảng quan tâm.
     *
     * <p>Task ở trạng thái FULFILLED (đã được duyệt hoàn thành) và CANCELLED không
     * còn chiếm nguồn lực nên bị loại ngay từ truy vấn. SUBMITTED thì vẫn tính, vì
     * PM có thể trả lại và công việc chưa thực sự kết thúc.
     */
    public List<EffortInterval> plannedWorkIntervals(Integer staffId, LocalDate from, LocalDate to) {
        List<EffortInterval> out = new ArrayList<>();
        for (Task t : taskRepo.findPlannedWorkByStaff(staffId, from, to)) {
            BigDecimal rate = effortPercentOf(t.getPlannedHours(), t.getStartDate(), t.getDueDate());
            if (rate.signum() <= 0) {
                continue;
            }
            out.add(intervalOfTask(t, rate));
        }
        return out;
    }

    /** Quy một task đã biết mức chiếm dụng thành khoảng đầu vào cho thuật toán quét. */
    private EffortInterval intervalOfTask(Task t, BigDecimal rate) {
        return new EffortInterval(
                EffortInterval.KIND_PLANNED_WORK,
                t.getTaskId(),
                t.getTitle(),
                t.getProject() != null ? t.getProject().getProjectId() : null,
                t.getProject() != null ? t.getProject().getProjectName() : null,
                rate,
                t.getStartDate(),
                t.getDueDate());
    }

    /**
     * Năng lực đã giữ chỗ của nhân sự: các bản ghi phân bổ sinh ra từ một yêu cầu
     * nguồn lực đã được duyệt và đang còn hiệu lực.
     *
     * <p>Điều kiện allocation_request_id khác null là thứ phân biệt "phân bổ chính
     * thức" với các dòng phân bổ do luồng khác tạo ra, nhờ đó hai chuỗi số không
     * bao giờ đếm trùng cùng một bản ghi.
     */
    public List<EffortInterval> reservationIntervals(Integer staffId, LocalDate from, LocalDate to) {
        List<EffortInterval> out = new ArrayList<>();
        for (Allocation a : assignmentRepo.findReservationsByStaffInRange(staffId, from, to)) {
            BigDecimal rate = a.getAllocationPercent();
            if (rate == null || rate.signum() <= 0) {
                continue;
            }
            out.add(new EffortInterval(
                    EffortInterval.KIND_RESERVATION,
                    a.getAssignmentId(),
                    a.getProject() != null ? a.getProject().getProjectName() : null,
                    a.getProject() != null ? a.getProject().getProjectId() : null,
                    a.getProject() != null ? a.getProject().getProjectName() : null,
                    rate.setScale(SCALE, RoundingMode.HALF_UP),
                    a.getStartDate(),
                    a.getEndDate()));
        }
        return out;
    }

    // ── quét trục thời gian ─────────────────────────────────────────────

    /**
     * Cắt trục thời gian tại mọi mốc bắt đầu / kết thúc rồi tính tổng mức chiếm
     * dụng trên từng đoạn. Trong mỗi đoạn giá trị là hằng số, nên chỉ cần cộng một
     * lần cho cả đoạn thay vì cho từng ngày.
     *
     * <p>Đoạn nào không chứa ngày công nào (rơi trọn vào cuối tuần hoặc ngày lễ) bị
     * loại, vì mức tải trong những ngày đó không có ý nghĩa.
     *
     * @param intervals các khoảng chiếm dụng; đã được lọc theo nhân sự ở tầng trên
     * @param from      giới hạn dưới của khoảng quan tâm
     * @param to        giới hạn trên của khoảng quan tâm
     */
    public List<EffortSegmentDto> toSegments(List<EffortInterval> intervals, LocalDate from, LocalDate to) {
        List<LocalDate> marks = boundaries(intervals, from, to);
        List<EffortSegmentDto> out = new ArrayList<>();
        for (int i = 0; i + 1 < marks.size(); i++) {
            LocalDate segFrom = marks.get(i);
            LocalDate segTo = marks.get(i + 1).minusDays(1);
            if (segTo.isBefore(segFrom)) {
                continue;
            }
            BigDecimal value = rateOn(intervals, segFrom);
            if (value.signum() == 0) {
                continue;
            }
            int wd = workingDays.countWorkingDays(segFrom, segTo);
            if (wd == 0) {
                continue;
            }
            out.add(new EffortSegmentDto(segFrom, segTo, value, wd));
        }
        return out;
    }

    /** Mức cao nhất trong chuỗi đoạn; 0 khi chuỗi rỗng. */
    public BigDecimal peakOf(List<EffortSegmentDto> segments) {
        BigDecimal max = BigDecimal.ZERO;
        for (EffortSegmentDto s : segments) {
            if (s.percent().compareTo(max) > 0) {
                max = s.percent();
            }
        }
        return max;
    }

    // ── API DUY NHẤT cho mọi quyết định capacity ────────────────────────

    /**
     * Mức tải kế hoạch theo ngày của một nhân sự, trả về dưới dạng chuỗi đoạn hằng.
     *
     * <p>Đây là hàm nền của mọi màn hình hiển thị workload. Bên gọi KHÔNG được tự
     * cộng lại phần trăm từ danh sách phân bổ — làm vậy sẽ ra con số không theo ngày
     * và lệch với những gì màn hình khác đang hiện.
     */
    public List<EffortSegmentDto> utilizationSegments(Integer staffId, LocalDate from, LocalDate to) {
        return toSegments(plannedWorkIntervals(staffId, from, to), from, to);
    }

    /**
     * Đỉnh tải trong khoảng — con số DUY NHẤT được phép dùng để ra quyết định
     * capacity (chọn ứng viên, chặn vượt trần, phát hiện xung đột).
     *
     * <p>Cố ý dùng đỉnh chứ không dùng trung bình: một người rảnh 20% suốt hai tuần
     * đầu rồi 180% trong tuần giữa thì trung bình vẫn dưới trần, trong khi thực tế
     * tuần giữa người đó không thể làm nổi. Trung bình che mất đúng khoảng nguy hiểm.
     *
     * @return phần trăm đỉnh; 0 nếu nhân sự không có việc nào trong khoảng
     */
    public BigDecimal peakUtilization(Integer staffId, LocalDate from, LocalDate to) {
        return peakOf(utilizationSegments(staffId, from, to));
    }

    /**
     * Đỉnh tải trong cửa sổ mặc định tính từ hôm nay — dùng cho các màn không gắn
     * với một khoảng thời gian cụ thể (kho nguồn lực, bảng điều khiển).
     */
    public BigDecimal peakUtilizationFromToday(Integer staffId) {
        LocalDate today = LocalDate.now();
        return peakUtilization(staffId, today, today.plusDays(DEFAULT_HORIZON_DAYS));
    }

    /**
     * Đỉnh tải của NHIỀU nhân sự trong một lượt, dùng cho danh sách.
     *
     * <p>Chỉ một truy vấn cho cả danh sách thay vì mỗi người một truy vấn, nên màn
     * kho nguồn lực với vài trăm nhân sự không còn tạo ra vài trăm lần đi lại CSDL.
     *
     * @return map staffId → phần trăm đỉnh; nhân sự không có việc vẫn có mặt với giá trị 0
     */
    public Map<Integer, BigDecimal> peakUtilizationOf(Collection<Integer> staffIds,
                                                      LocalDate from, LocalDate to) {
        Map<Integer, BigDecimal> result = new LinkedHashMap<>();
        for (Integer id : staffIds) {
            result.put(id, BigDecimal.ZERO);
        }
        if (staffIds.isEmpty()) {
            return result;
        }
        Map<Integer, List<EffortInterval>> byStaff = new LinkedHashMap<>();
        for (Task t : taskRepo.findPlannedWorkByStaffIds(staffIds, from, to)) {
            BigDecimal rate = effortPercentOf(t.getPlannedHours(), t.getStartDate(), t.getDueDate());
            if (rate.signum() <= 0 || t.getAssignedStaff() == null) {
                continue;
            }
            byStaff.computeIfAbsent(t.getAssignedStaff().getStaffId(), k -> new ArrayList<>())
                    .add(intervalOfTask(t, rate));
        }
        for (Map.Entry<Integer, List<EffortInterval>> e : byStaff.entrySet()) {
            result.put(e.getKey(), peakOf(toSegments(e.getValue(), from, to)));
        }
        return result;
    }

    /**
     * Phân loại một mức tải thành nhãn trạng thái mà các màn hình đang dùng.
     * Gom về đây để "over" ở kho nguồn lực, ở bảng điều khiển và ở màn xung đột
     * luôn cùng một định nghĩa.
     */
    public String utilizationStatus(BigDecimal peakPercent) {
        if (peakPercent == null || peakPercent.signum() <= 0) {
            return STATUS_AVAILABLE;
        }
        return peakPercent.compareTo(overAllocationThreshold()) > 0 ? STATUS_OVER : STATUS_ALLOCATED;
    }

    /** Mức tải này có bị coi là quá tải không. */
    public boolean isOverAllocated(BigDecimal peakPercent) {
        return peakPercent != null && peakPercent.compareTo(overAllocationThreshold()) > 0;
    }

    /**
     * Kiểm tra việc nhận thêm một phần công suất có làm nhân sự vượt trần không.
     *
     * <p>Dùng ở bước Team Lead chọn ứng viên và bước Project Manager duyệt. Tại thời
     * điểm đó dự án chưa có task nào nên đỉnh tải hiện tại có thể bằng 0; phần trăm
     * đang được hỏi vì thế phải được cộng thêm vào thì phép kiểm tra mới có nghĩa.
     *
     * @param staffId         nhân sự đang xét
     * @param from            đầu khoảng của yêu cầu
     * @param to              cuối khoảng của yêu cầu
     * @param additionalPercent phần công suất mà yêu cầu đang xin
     * @return kết quả gồm đỉnh hiện tại, tổng sau khi cộng và kết luận vượt trần
     */
    public CapacityCheck checkCapacity(Integer staffId, LocalDate from, LocalDate to,
                                       BigDecimal additionalPercent) {
        BigDecimal peak = peakUtilization(staffId, from, to);
        BigDecimal add = additionalPercent != null ? additionalPercent : BigDecimal.ZERO;
        BigDecimal total = peak.add(add);
        BigDecimal remaining = FULL_CAPACITY.subtract(peak);
        if (remaining.signum() < 0) {
            remaining = BigDecimal.ZERO;
        }
        return new CapacityCheck(peak, add, total, remaining,
                total.compareTo(overAllocationThreshold()) > 0);
    }

    /**
     * Kết quả một lần kiểm tra công suất. Các con số đã tính sẵn ở đây để DTO và
     * giao diện chỉ việc hiển thị, không nơi nào phải làm phép trừ {@code 100 - used}.
     *
     * @param peakPercent      đỉnh tải hiện tại trong khoảng
     * @param requestPercent   phần công suất đang được hỏi thêm
     * @param totalPercent     tổng sau khi cộng
     * @param remainingPercent phần còn trống so với trần, không âm
     * @param overCapacity     tổng đã vượt ngưỡng quá tải hay chưa
     */
    public record CapacityCheck(BigDecimal peakPercent,
                                BigDecimal requestPercent,
                                BigDecimal totalPercent,
                                BigDecimal remainingPercent,
                                boolean overCapacity) {
    }

    /** Các đoạn vượt ngưỡng cho trước — dùng để dựng danh sách xung đột. */
    public List<EffortSegmentDto> segmentsAbove(List<EffortSegmentDto> segments, BigDecimal threshold) {
        List<EffortSegmentDto> out = new ArrayList<>();
        for (EffortSegmentDto s : segments) {
            if (s.percent().compareTo(threshold) > 0) {
                out.add(s);
            }
        }
        return out;
    }

    // ── bức tranh tổng hợp ──────────────────────────────────────────────

    /**
     * Dựng toàn bộ bức tranh tải của một nhân sự trong khoảng thời gian cho trước:
     * hai chuỗi số, hai điểm cực đại và hai loại xung đột.
     *
     * <p>Reservation Conflict xuất hiện khi tổng mức giữ chỗ vượt 100% — nhân sự đã
     * được hứa hẹn nhiều hơn khả năng. Workload Conflict xuất hiện khi khối lượng
     * task của một dự án vượt quá mức đã giữ chỗ cho chính dự án đó — PM giao việc
     * quá phần được duyệt.
     *
     * <p>Không cần loại xung đột thứ ba cho trường hợp "tổng tải kế hoạch vượt
     * 100%": nếu khối lượng của mọi dự án đều nằm trong mức giữ chỗ của nó, và tổng
     * mức giữ chỗ không vượt 100%, thì tổng khối lượng cũng không thể vượt 100%.
     * Mọi tình trạng quá tải thực đều buộc phải lộ ra ở một trong hai loại trên.
     */
    public StaffEffortTimelineDto timelineOf(Staff staff, LocalDate from, LocalDate to) {
        Integer staffId = staff.getStaffId();
        List<EffortInterval> reserved = reservationIntervals(staffId, from, to);
        List<EffortInterval> planned = plannedWorkIntervals(staffId, from, to);

        List<EffortSegmentDto> reservedSegments = toSegments(reserved, from, to);
        List<EffortSegmentDto> plannedSegments = toSegments(planned, from, to);

        return StaffEffortTimelineDto.builder()
                .staffId(staffId)
                .fullName(staff.getFullName())
                .fromDate(from)
                .toDate(to)
                .reservedSegments(reservedSegments)
                .plannedSegments(plannedSegments)
                .peakReservedPercent(peakOf(reservedSegments))
                .peakPlannedPercent(peakOf(plannedSegments))
                .reservationConflicts(segmentsAbove(reservedSegments, FULL_CAPACITY))
                .workloadConflicts(workloadConflicts(reserved, planned, from, to))
                .build();
    }

    /**
     * Tìm các đoạn mà khối lượng task của một dự án vượt mức đã giữ chỗ cho chính
     * dự án đó. So sánh được thực hiện riêng cho từng dự án: gộp chung mọi dự án sẽ
     * che mất trường hợp một dự án bị giao quá tay trong khi dự án khác còn dư chỗ.
     */
    private List<StaffEffortTimelineDto.ProjectOverloadDto> workloadConflicts(
            List<EffortInterval> reserved, List<EffortInterval> planned, LocalDate from, LocalDate to) {

        Map<Long, String> projectNames = new LinkedHashMap<>();
        for (EffortInterval i : planned) {
            if (i.projectId() != null) {
                projectNames.putIfAbsent(i.projectId(), i.projectName());
            }
        }

        List<StaffEffortTimelineDto.ProjectOverloadDto> out = new ArrayList<>();
        for (Map.Entry<Long, String> e : projectNames.entrySet()) {
            Long projectId = e.getKey();
            List<EffortInterval> p = filterByProject(planned, projectId);
            List<EffortInterval> r = filterByProject(reserved, projectId);

            // Cắt trục theo mốc của CẢ HAI chuỗi để không bỏ sót thời điểm mức giữ
            // chỗ thay đổi trong lúc khối lượng task giữ nguyên.
            List<EffortInterval> both = new ArrayList<>(p);
            both.addAll(r);
            List<LocalDate> marks = boundaries(both, from, to);

            for (int i = 0; i + 1 < marks.size(); i++) {
                LocalDate segFrom = marks.get(i);
                LocalDate segTo = marks.get(i + 1).minusDays(1);
                if (segTo.isBefore(segFrom) || workingDays.countWorkingDays(segFrom, segTo) == 0) {
                    continue;
                }
                BigDecimal used = rateOn(p, segFrom);
                BigDecimal booked = rateOn(r, segFrom);
                if (used.compareTo(booked) > 0) {
                    out.add(StaffEffortTimelineDto.ProjectOverloadDto.builder()
                            .projectId(projectId)
                            .projectName(e.getValue())
                            .fromDate(segFrom)
                            .toDate(segTo)
                            .plannedPercent(used)
                            .reservedPercent(booked)
                            .build());
                }
            }
        }
        return out;
    }

    // ── hàm phụ trợ ─────────────────────────────────────────────────────

    private List<EffortInterval> filterByProject(List<EffortInterval> intervals, Long projectId) {
        List<EffortInterval> out = new ArrayList<>();
        for (EffortInterval i : intervals) {
            if (projectId.equals(i.projectId())) {
                out.add(i);
            }
        }
        return out;
    }

    /**
     * Tập mốc cắt trục thời gian: ngày bắt đầu của mỗi khoảng, và ngày ngay sau
     * ngày kết thúc. Các khoảng được cắt bớt cho nằm gọn trong [from, to].
     */
    private List<LocalDate> boundaries(List<EffortInterval> intervals, LocalDate from, LocalDate to) {
        TreeSet<LocalDate> marks = new TreeSet<>();
        for (EffortInterval i : intervals) {
            if (i.startDate() == null || i.endDate() == null) {
                continue;
            }
            LocalDate s = i.startDate().isBefore(from) ? from : i.startDate();
            LocalDate e = i.endDate().isAfter(to) ? to : i.endDate();
            if (e.isBefore(s)) {
                continue;
            }
            marks.add(s);
            marks.add(e.plusDays(1));
        }
        return new ArrayList<>(marks);
    }

    /** Tổng mức chiếm dụng tại một ngày cụ thể. */
    private BigDecimal rateOn(List<EffortInterval> intervals, LocalDate day) {
        BigDecimal sum = BigDecimal.ZERO;
        for (EffortInterval i : intervals) {
            if (i.startDate() == null || i.endDate() == null) {
                continue;
            }
            if (!day.isBefore(i.startDate()) && !day.isAfter(i.endDate())) {
                sum = sum.add(i.percentPerDay());
            }
        }
        return sum.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
