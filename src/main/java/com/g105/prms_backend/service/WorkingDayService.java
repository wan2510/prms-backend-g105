package com.g105.prms_backend.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;

import jakarta.annotation.PostConstruct;

/**
 * Nguồn duy nhất định nghĩa "ngày công" của toàn hệ thống.
 *
 * <p>Ngày công = thứ Hai đến thứ Sáu, trừ các ngày nghỉ lễ khai trong
 * {@code prms.working-day.holidays} (application.properties). Mọi phép tính
 * effort đều đi qua đây, nên khi cần đổi quy tắc (làm việc thứ Bảy, lịch nghỉ
 * riêng...) chỉ phải sửa đúng một chỗ.
 *
 * <p>Vì sao ngày lễ nằm ở file cấu hình chứ không phải một bảng CSDL: PRMS_DB
 * giữ nguyên schema gốc, không thêm bảng mới. Đánh đổi là muốn sửa danh sách lễ
 * thì phải sửa file và khởi động lại backend — chấp nhận được vì lịch nghỉ chỉ
 * đổi mỗi năm một lần.
 *
 * <p>Để trống {@code prms.working-day.holidays} là hợp lệ: khi đó chỉ thứ Bảy và
 * Chủ nhật bị loại, mọi ngày lễ được tính như ngày công bình thường.
 *
 * <p>Cố ý KHÔNG trừ ngày nghỉ phép cá nhân: nếu nghỉ phép làm giảm số ngày công
 * của task thì effort của các task đã lập kế hoạch sẽ nhảy số mỗi lần một đơn nghỉ
 * phép được duyệt, khiến dữ liệu lịch sử không còn tái lập được.
 */
@Service
public class WorkingDayService {

    /** Số giờ làm việc tiêu chuẩn của một ngày công, dùng làm mẫu số khi quy giờ ra %. */
    public static final int STANDARD_HOURS_PER_DAY = 8;

    /**
     * Chặn khoảng ngày phi lý (khoảng 20 năm). Không có mốc này thì một bản ghi
     * hỏng kiểu due_date = 9999-12-31 sẽ khiến vòng lặp chạy hàng triệu vòng và
     * treo request thay vì báo lỗi rõ ràng.
     */
    private static final long MAX_SPAN_DAYS = 7400L;

    /** Danh sách ngày lễ dạng yyyy-MM-dd phân cách bằng dấu phẩy; rỗng = không có lễ. */
    @Value("${prms.working-day.holidays:}")
    private String holidayConfig;

    private Set<LocalDate> holidays = Set.of();

    /**
     * Phân tích danh sách ngày lễ đúng một lần lúc khởi động — sau đó chỉ còn là
     * tra cứu trong Set, không tốn kém gì trong vòng lặp đếm ngày.
     *
     * <p>Ngày sai định dạng làm ứng dụng KHÔNG khởi động được. Đó là chủ ý: hỏng
     * lúc start thì thấy ngay, còn bỏ qua thầm lặng sẽ khiến mọi con số effort
     * sai suốt mà không ai biết.
     */
    @PostConstruct
    void parseHolidays() {
        String raw = holidayConfig == null ? "" : holidayConfig;
        try {
            holidays = Arrays.stream(raw.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(LocalDate::parse)
                    .collect(Collectors.toUnmodifiableSet());
        } catch (DateTimeParseException e) {
            throw new IllegalStateException(
                    "prms.working-day.holidays chứa ngày sai định dạng (cần yyyy-MM-dd): "
                            + e.getParsedString(), e);
        }
    }

    /**
     * Một ngày có phải ngày công không.
     *
     * @param date ngày cần kiểm tra; null được coi là không phải ngày công
     */
    public boolean isWorkingDay(LocalDate date) {
        if (date == null) {
            return false;
        }
        return !isWeekend(date) && !holidays.contains(date);
    }

    /**
     * Đếm số ngày công trong khoảng đóng [from, to] — đây chính là mẫu số `b`
     * trong công thức effort.
     *
     * @param from ngày bắt đầu (tính cả ngày này)
     * @param to   ngày kết thúc (tính cả ngày này)
     * @return số ngày công; 0 nếu thiếu dữ liệu hoặc khoảng đảo ngược
     * @throws AppException khi khoảng ngày dài phi lý — dấu hiệu dữ liệu hỏng
     */
    public int countWorkingDays(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            return 0;
        }
        long span = ChronoUnit.DAYS.between(from, to);
        if (span > MAX_SPAN_DAYS) {
            throw new AppException(
                    "Khoảng thời gian từ " + from + " đến " + to + " dài bất thường; "
                            + "hãy kiểm tra lại ngày bắt đầu và ngày kết thúc.",
                    HttpStatus.BAD_REQUEST);
        }
        int count = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (!isWeekend(d) && !holidays.contains(d)) {
                count++;
            }
        }
        return count;
    }

    /** Khoảng [from, to] có chứa ít nhất một ngày công không. */
    public boolean hasWorkingDay(LocalDate from, LocalDate to) {
        return countWorkingDays(from, to) > 0;
    }

    private boolean isWeekend(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY;
    }
}
