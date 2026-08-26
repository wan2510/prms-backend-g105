package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.effort.EffortInterval;
import com.g105.prms_backend.model.dto.effort.EffortSegmentDto;
import com.g105.prms_backend.model.dto.effort.StaffAllocationCalendarDto;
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
     * Các trạng thái task được coi là CÒN HIỆU LỰC, tức còn chiếm nguồn lực của
     * người được giao. Danh sách khớp đúng vòng đời task của PRMS:
     *
     * <ul>
     *   <li>{@code PENDING} — Project Manager vừa giao, nhân viên chưa nhận. Công
     *       việc đã được lên kế hoạch nên đã chiếm chỗ trong lịch.</li>
     *   <li>{@code RECEIVED} — nhân viên đã nhận và đang làm.</li>
     *   <li>{@code CHECKED} — bước kiểm tra trung gian; hệ thống đồng bộ sang Azure
     *       DevOps với trạng thái "Doing", tức vẫn đang trong quá trình làm.</li>
     *   <li>{@code SUBMITTED} — nhân viên đã nộp nhưng Project Manager chưa duyệt.
     *       Còn tính vì Project Manager có thể trả lại, khi đó công việc chưa xong.</li>
     *   <li>{@code REQUESTING} — Project Manager đã trả lại kèm lý do, nhân viên
     *       đang sửa để nộp lại.</li>
     * </ul>
     *
     * <p>Hai trạng thái KHÔNG còn chiếm nguồn lực: {@code FULFILLED} (Project Manager
     * đã duyệt hoàn thành, hoặc Azure trả về Done/Closed/Completed/Resolved) và
     * {@code CANCELLED} (task bị gỡ, hiện chỉ sinh ra từ trạng thái Removed phía Azure).
     *
     * <p>Cố ý liệt kê danh sách DƯƠNG thay vì loại trừ {@code FULFILLED/CANCELLED}:
     * nếu sau này ràng buộc {@code chk_task_status} có thêm trạng thái mới, cách loại
     * trừ sẽ âm thầm coi nó là còn hiệu lực, còn cách này buộc người thêm trạng thái
     * phải quyết định tường minh.
     */
    public static final Set<String> ACTIVE_TASK_STATUSES =
            Set.of("PENDING", "RECEIVED", "CHECKED", "SUBMITTED", "REQUESTING");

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
     * Ba tham số của mô hình (số giờ chuẩn, ngưỡng quá tải, độ dài cửa sổ) đều lấy
     * qua đây. Các service khác hỏi lại qua những hàm bên dưới chứ không tự đọc cấu
     * hình, để không xảy ra cảnh hai màn hình chạy theo hai giá trị khác nhau.
     */
    private final EffortSettingsService settings;

    /** Ngày đầu của cửa sổ mặc định (hôm nay). */
    public LocalDate defaultWindowStart() {
        return LocalDate.now();
    }

    /**
     * Ngày cuối của cửa sổ mặc định.
     *
     * <p>Cần một cửa sổ vì đỉnh tải chỉ có nghĩa trên một khoảng: cộng dồn vô thời
     * hạn như cách cũ khiến người từng bận năm ngoái vẫn hiện là đang bận. Độ dài
     * do ADMIN đặt vì mỗi tổ chức có chu kỳ lập kế hoạch khác nhau.
     */
    public LocalDate defaultWindowEnd() {
        return defaultWindowStart().plusDays(settings.planningHorizonDays());
    }

    /** Ngưỡng quá tải hiện hành, đơn vị phần trăm. */
    public BigDecimal overAllocationThreshold() {
        return BigDecimal.valueOf(settings.overAllocationThresholdPercent());
    }

    /** Số giờ chuẩn một ngày công — để tầng hiển thị nói đúng mẫu số đang dùng. */
    public int standardHoursPerDay() {
        return workingDays.standardHoursPerDay();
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
        BigDecimal denominator = BigDecimal.valueOf((long) b * workingDays.standardHoursPerDay());
        return plannedHours.multiply(HUNDRED).divide(denominator, SCALE, RoundingMode.HALF_UP);
    }

    /** Tiện ích cho tầng hiển thị: cùng giá trị nhưng làm tròn 2 chữ số. */
    public BigDecimal forDisplay(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Số giờ tối đa MỘT người có thể nhận trong khoảng, tức mốc 100%.
     *
     * <p>Dùng để nói cho người nhập biết trần thay vì chỉ báo "quá 100%".
     */
    public BigDecimal maxPlannedHours(LocalDate from, LocalDate to) {
        int b = workingDays.countWorkingDays(from, to);
        return BigDecimal.valueOf((long) b * workingDays.standardHoursPerDay());
    }

    /**
     * Phép nghịch của {@link #effortPercentOf}: từ phần trăm suy ngược ra số giờ.
     *
     * <p>Vì sao cần: cột {@code effort_percent} là thứ DUY NHẤT được lưu (không
     * thêm cột giờ vào schema), nhưng màn hình sửa lại phải hiện đúng ô "số giờ"
     * mà người dùng đã nhập lúc tạo. Hai phép biến đổi dùng chung một mẫu số nên
     * đi vòng qua lại không làm sai lệch giá trị.
     *
     * @return số giờ tương ứng, làm tròn 2 chữ số; 0 khi thiếu dữ liệu
     */
    public BigDecimal plannedHoursOf(BigDecimal percent, LocalDate from, LocalDate to) {
        if (percent == null || percent.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return percent.multiply(maxPlannedHours(from, to))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    /**
     * Quy đổi giờ kế hoạch thành phần trăm cho MỘT dòng giữ chỗ, kèm toàn bộ luật
     * hợp lệ của cột {@code effort_percent} (ràng buộc DB: 0 &lt; giá trị &le; 100).
     *
     * <p>Đây là cửa duy nhất để sinh phần trăm giữ chỗ. Trước đây người dùng gõ
     * thẳng phần trăm vào form nên cùng một khái niệm có hai cách ra giá trị —
     * số PM gõ và số hệ thống tính từ task — và hai số đó không có gì bảo đảm
     * khớp nhau. Nay chỉ còn một đường: nhập giờ, hệ thống quy đổi.
     *
     * @param plannedHours số giờ người nhập cần cho một người
     * @param from         ngày bắt đầu khoảng cần người
     * @param to           ngày kết thúc khoảng cần người
     * @return phần trăm mỗi ngày công, đã làm tròn về 2 chữ số để khớp cột DB
     * @throws AppException khi thiếu giờ, khoảng ngày không có ngày công nào, hoặc
     *                      số giờ vượt quá sức một người trong khoảng đó
     */
    public BigDecimal reservationPercentFromHours(BigDecimal plannedHours, LocalDate from, LocalDate to) {
        return percentFromHours(plannedHours, from, to,
                "Hãy giảm giờ, kéo dài thời gian, hoặc tăng số lượng người.");
    }

    /**
     * Cùng luật với {@link #reservationPercentFromHours} nhưng dành cho MỘT TASK.
     *
     * <p>Vì sao task cũng phải chịu trần 100%: một task chỉ giao cho một người, nên
     * giờ kế hoạch của nó không thể vượt quá sức người đó làm trong khoảng đã đặt.
     * Thiếu chốt này thì một task 40 giờ đặt vào khoảng chỉ có 1 ngày công sẽ lặng lẽ
     * sinh ra 500%/ngày, và con số đó chảy thẳng vào mọi màn hình tải việc — người
     * dùng thấy "500%" mà không biết sai từ đâu. Chặn ngay lúc nhập thì lỗi hiện ra
     * đúng chỗ gây ra nó.
     *
     * <p>Lời khuyên khác với giữ chỗ: task không chia được cho nhiều người, nên cách
     * xử lý là kéo dài hạn hoặc tách nhỏ task chứ không phải tăng số lượng người.
     */
    public BigDecimal taskPercentFromHours(BigDecimal plannedHours, LocalDate from, LocalDate to) {
        return percentFromHours(plannedHours, from, to,
                "Hãy kéo dài hạn hoàn thành, giảm giờ, hoặc tách thành nhiều task nhỏ.");
    }

    private BigDecimal percentFromHours(BigDecimal plannedHours, LocalDate from, LocalDate to,
                                        String remedy) {
        if (plannedHours == null || plannedHours.signum() <= 0) {
            throw new AppException("Cần nhập số giờ kế hoạch lớn hơn 0 để hệ thống tính được %effort.",
                    HttpStatus.BAD_REQUEST);
        }
        int days = workingDays.countWorkingDays(from, to);
        BigDecimal capacity = maxPlannedHours(from, to);
        if (capacity.signum() <= 0) {
            throw new AppException(
                    "Khoảng thời gian đã chọn không có ngày công nào (rơi trọn vào cuối tuần), "
                            + "nên không quy đổi được số giờ ra %effort.",
                    HttpStatus.BAD_REQUEST);
        }
        if (plannedHours.compareTo(capacity) > 0) {
            // Lịch làm việc cả tuần nên mọi ngày trong khoảng đều là ngày công.
            throw new AppException(
                    "Khoảng " + from + " → " + to + " chỉ có " + days + " ngày công ("
                            + workingDays.standardHoursPerDay() + " giờ/ngày, tính cả tuần), "
                            + "tức tối đa " + capacity.stripTrailingZeros().toPlainString()
                            + " giờ là đã 100%. Bạn đang nhập "
                            + plannedHours.stripTrailingZeros().toPlainString() + " giờ, tương đương "
                            + forDisplay(effortPercentOf(plannedHours, from, to)).stripTrailingZeros().toPlainString()
                            + "%/ngày công. " + remedy,
                    HttpStatus.BAD_REQUEST);
        }
        return forDisplay(effortPercentOf(plannedHours, from, to));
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
        for (Task t : taskRepo.findPlannedWorkByStaff(staffId, from, to, ACTIVE_TASK_STATUSES)) {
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
        return peakUtilization(staffId, defaultWindowStart(), defaultWindowEnd());
    }

    /**
     * Đỉnh mức GIỮ CHỖ (reservation — phân bổ nguồn lực đã duyệt) theo ngày trong
     * một khoảng: với mỗi ngày cộng %allocation của mọi phân bổ đang chồng ngày đó,
     * rồi lấy giá trị cao nhất. Đây chính là con số màn LỊCH phân bổ tô đỏ khi vượt
     * trần — nguồn của xung đột "sắp diễn ra" dựa trên phân bổ chứ không phải task.
     */
    public BigDecimal peakReservation(Integer staffId, LocalDate from, LocalDate to) {
        return peakOf(toSegments(reservationIntervals(staffId, from, to), from, to));
    }

    /** Đỉnh mức giữ chỗ trong cửa sổ mặc định tính từ hôm nay. */
    public BigDecimal peakReservationFromToday(Integer staffId) {
        return peakReservation(staffId, defaultWindowStart(), defaultWindowEnd());
    }

    /**
     * Đỉnh tải dùng để PHÁT HIỆN XUNG ĐỘT phân bổ, tính từ hôm nay trong cửa sổ
     * mặc định. Lấy giá trị LỚN HƠN giữa hai chuỗi:
     * <ul>
     *   <li>mức GIỮ CHỖ (phân bổ nguồn lực đã duyệt) — xung đột "sắp diễn ra":
     *       nhân sự đã bị hứa cho nhiều dự án vượt quá trần dù chưa tới ngày, chưa
     *       có task nào;</li>
     *   <li>khối lượng TASK đã lập kế hoạch — xung đột theo công việc thực tế.</li>
     * </ul>
     * Nhờ đó xung đột hiện ra NGAY khi RM/PM phân bổ vượt trần, không phải đợi tới
     * khi có task hoặc tới đúng ngày quá tải. Hai chuỗi là hai khái niệm độc lập nên
     * KHÔNG cộng lại — chỉ so ai cao hơn thì con số đó dẫn dắt phát hiện.
     */
    public BigDecimal peakForConflictFromToday(Integer staffId) {
        BigDecimal reservation = peakReservationFromToday(staffId);
        BigDecimal planned = peakUtilizationFromToday(staffId);
        return reservation.compareTo(planned) >= 0 ? reservation : planned;
    }

    /**
     * Đỉnh tải của nhiều nhân sự trong cửa sổ mặc định — dạng rút gọn để bên gọi
     * không phải tự dựng khoảng thời gian, nhờ đó độ dài cửa sổ chỉ được quyết định
     * tại đúng một nơi.
     */
    public Map<Integer, BigDecimal> peakUtilizationOf(Collection<Integer> staffIds) {
        return peakUtilizationOf(staffIds, defaultWindowStart(), defaultWindowEnd());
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
        for (Task t : taskRepo.findPlannedWorkByStaffIds(staffIds, from, to, ACTIVE_TASK_STATUSES)) {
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
     * Như trên nhưng có xét "nhân viên cốt lõi": người cốt lõi (HR đánh dấu) được
     * phép nhận effort VƯỢT TRẦN nên KHÔNG bị coi là quá tải cho mục đích CHẶN xử lý
     * (vd chặn đóng vụ việc). Lưu ý: xung đột quá tải vẫn được tạo để theo dõi —
     * chỗ tạo xung đột dùng ngưỡng thường, không gọi hàm này.
     */
    public boolean isOverAllocated(com.g105.prms_backend.model.entity.Staff staff, BigDecimal peakPercent) {
        if (staff != null && staff.isCore()) {
            return false;
        }
        return isOverAllocated(peakPercent);
    }

    /**
     * Kiểm tra việc nhận thêm một phần công suất có làm nhân sự vượt trần không.
     *
     * <p>Dùng ở bước Team Lead chọn ứng viên và bước Project Manager duyệt. Đỉnh tải
     * hiện tại phải tính CẢ mức GIỮ CHỖ (phân bổ đã duyệt, dù dự án chưa có task) lẫn
     * khối lượng TASK đã lập kế hoạch — lấy giá trị LỚN HƠN, đúng như
     * {@link #peakForConflictFromToday} dùng khi phát hiện xung đột. Trước đây chỉ lấy
     * {@code peakUtilization} (task) nên một nhân sự đã bị phân bổ 75% ở dự án khác
     * (chưa gắn task) vẫn hiện "đang dùng 0%", khiến bảng ứng viên báo "còn đủ công
     * suất" sai và bỏ sót xung đột quá tải. Đỉnh tính theo ĐỈNH THEO NGÀY trong khoảng
     * [from,to] nên phần trăm đang xin (áp trên cùng những ngày đó) cộng thêm là hợp lệ.
     *
     * @param staffId         nhân sự đang xét
     * @param from            đầu khoảng của yêu cầu
     * @param to              cuối khoảng của yêu cầu
     * @param additionalPercent phần công suất mà yêu cầu đang xin
     * @return kết quả gồm đỉnh hiện tại, tổng sau khi cộng và kết luận vượt trần
     */
    public CapacityCheck checkCapacity(Integer staffId, LocalDate from, LocalDate to,
                                       BigDecimal additionalPercent) {
        BigDecimal reservation = peakReservation(staffId, from, to);
        BigDecimal planned = peakUtilization(staffId, from, to);
        BigDecimal peak = reservation.compareTo(planned) >= 0 ? reservation : planned;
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
     * ALLOCATION EFFORT theo NGÀY cho màn hình dạng lịch (T2–T6). Với mỗi ngày công
     * trong [from, to], cộng mức phân bổ (reservation) của mọi allocation đang chồng
     * ngày đó, tách theo từng dự án, và đánh dấu conflict nếu tổng vượt ngưỡng quá
     * tải. Cuối tuần/ngày lễ bị bỏ ngay tại đây (dùng {@link WorkingDayService}), nên
     * giao diện chỉ việc vẽ.
     */
    public StaffAllocationCalendarDto allocationCalendar(Staff staff, LocalDate from, LocalDate to) {
        List<EffortInterval> reserved = reservationIntervals(staff.getStaffId(), from, to);
        BigDecimal threshold = overAllocationThreshold();

        // Thứ tự dự án theo lần xuất hiện đầu tiên — làm HÀNG cho lịch.
        java.util.LinkedHashMap<Long, String> projectNames = new java.util.LinkedHashMap<>();
        for (EffortInterval iv : reserved) {
            if (iv.projectId() != null) {
                projectNames.putIfAbsent(iv.projectId(), iv.projectName());
            }
        }

        List<StaffAllocationCalendarDto.Day> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (!workingDays.isWorkingDay(d)) {
                continue;
            }
            java.util.LinkedHashMap<Long, BigDecimal> perProject = new java.util.LinkedHashMap<>();
            BigDecimal total = BigDecimal.ZERO;
            for (EffortInterval iv : reserved) {
                if (iv.startDate() == null || iv.endDate() == null
                        || d.isBefore(iv.startDate()) || d.isAfter(iv.endDate())) {
                    continue;
                }
                perProject.merge(iv.projectId(), iv.percentPerDay(), BigDecimal::add);
                total = total.add(iv.percentPerDay());
            }
            List<StaffAllocationCalendarDto.Cell> cells = new ArrayList<>();
            for (var e : perProject.entrySet()) {
                cells.add(StaffAllocationCalendarDto.Cell.builder()
                        .projectId(e.getKey())
                        .projectName(projectNames.get(e.getKey()))
                        .percent(forDisplay(e.getValue()))
                        .build());
            }
            days.add(StaffAllocationCalendarDto.Day.builder()
                    .date(d)
                    .dayOfWeek(d.getDayOfWeek().name())
                    .totalPercent(forDisplay(total))
                    .conflict(total.compareTo(threshold) > 0)
                    .cells(cells)
                    .build());
        }

        List<StaffAllocationCalendarDto.ProjectRef> projects = new ArrayList<>();
        for (var e : projectNames.entrySet()) {
            projects.add(StaffAllocationCalendarDto.ProjectRef.builder()
                    .projectId(e.getKey()).projectName(e.getValue()).build());
        }

        return StaffAllocationCalendarDto.builder()
                .staffId(staff.getStaffId())
                .fullName(staff.getFullName())
                .fromDate(from)
                .toDate(to)
                .overThreshold(threshold)
                .projects(projects)
                .days(days)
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
