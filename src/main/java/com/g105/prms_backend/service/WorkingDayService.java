package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;

/**
 * Nguồn duy nhất định nghĩa "ngày công" của toàn hệ thống.
 *
 * <p>Ngày công = Thứ Hai đến Thứ Bảy; CHỦ NHẬT là ngày nghỉ nên KHÔNG tính vào ngày
 * công. Điều này khớp với việc date-picker chặn không cho chọn Chủ Nhật khi tạo yêu
 * cầu/phân bổ: một khoảng có Chủ Nhật sẽ được chia cho ít ngày công hơn, nên %effort
 * mỗi ngày cao hơn (đúng thực tế). Mọi phép tính effort đều đi qua đây, nên khi cần
 * đổi quy tắc chỉ phải sửa đúng một chỗ.
 *
 * <p><b>Giới hạn đã biết:</b> lớp này CHƯA trừ ngày nghỉ lễ. Hệ thống hiện không lưu
 * lịch nghỉ ở bất kỳ đâu, và việc bổ sung sẽ phải thêm bảng mới vào cơ sở dữ liệu —
 * điều nằm ngoài phạm vi cho phép. Hệ quả cụ thể: một task chạy qua kỳ nghỉ Tết sẽ
 * được chia cho nhiều ngày công hơn thực tế, nên mức chiếm dụng mỗi ngày tính ra
 * THẤP HƠN thực tế. Ví dụ 32 giờ trải trên tuần có ngày Quốc khánh: hệ thống tính
 * 5 ngày công ra 80%/ngày, trong khi đúng ra chỉ có 4 ngày công và phải là 100%/ngày.
 *
 * <p>Khi nào được phép thêm bảng lịch nghỉ, chỉ cần sửa {@link #isWorkingDay} và
 * {@link #countWorkingDays} trong lớp này; không nơi nào khác trong dự án tự đếm
 * ngày công nên phần còn lại của hệ thống không phải thay đổi gì.
 *
 * <p>Cố ý KHÔNG trừ ngày nghỉ phép cá nhân: nếu nghỉ phép làm giảm số ngày công của
 * task thì effort của các task đã lập kế hoạch sẽ nhảy số mỗi lần một đơn nghỉ phép
 * được duyệt, khiến dữ liệu lịch sử không còn tái lập được.
 */
@Service
public class WorkingDayService {

    private final EffortSettingsService settings;

    public WorkingDayService(EffortSettingsService settings) {
        this.settings = settings;
    }

    /**
     * Số giờ làm việc tiêu chuẩn của một ngày công, dùng làm mẫu số khi quy giờ ra %.
     *
     * <p>Trước đây là hằng số 8 chôn trong mã nguồn. Nay ADMIN chỉnh được trên màn
     * cấu hình hệ thống, vì đây là quy ước lao động của từng doanh nghiệp chứ không
     * phải thông số kỹ thuật: nơi làm 8 giờ, nơi làm 7 giờ rưỡi, và giá trị đó phải
     * đổi được mà không cần sửa mã rồi triển khai lại.
     */
    public BigDecimal standardHoursPerDay() {
        return settings.standardHoursPerDay();
    }

    /**
     * Chặn khoảng ngày phi lý (khoảng 20 năm). Không có mốc này thì một bản ghi hỏng
     * kiểu due_date = 9999-12-31 sẽ khiến vòng lặp chạy hàng triệu vòng và treo
     * request thay vì báo lỗi rõ ràng.
     */
    private static final long MAX_SPAN_DAYS = 7400L;

    /**
     * Một ngày có phải ngày công không.
     *
     * @param date ngày cần kiểm tra; null được coi là không phải ngày công
     */
    public boolean isWorkingDay(LocalDate date) {
        // Chủ Nhật là ngày nghỉ → KHÔNG phải ngày công. Các ngày còn lại (T2–T7) là ngày công.
        return date != null && date.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    /**
     * Đếm số ngày công trong khoảng đóng [from, to] — đây chính là mẫu số {@code b}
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
        // Chủ Nhật nghỉ → trừ số ngày Chủ Nhật ra khỏi tổng số ngày trong khoảng [from,to].
        // Cách tính: tổng ngày - số Chủ Nhật (khớp với việc date-picker chặn không cho chọn CN).
        long total = span + 1;
        // fromDow: T2=1..T7=6, CN=0 (đưa Chủ Nhật về 0 để tính khoảng cách tới CN đầu tiên).
        int fromDow = from.getDayOfWeek().getValue() % 7;
        long daysToFirstSunday = (7 - fromDow) % 7;      // số ngày từ 'from' tới Chủ Nhật đầu tiên
        long sundays = daysToFirstSunday >= total
                ? 0
                : 1 + (total - daysToFirstSunday - 1) / 7;
        return (int) (total - sundays);
    }

    /** Khoảng [from, to] có chứa ít nhất một ngày công không. */
    public boolean hasWorkingDay(LocalDate from, LocalDate to) {
        return countWorkingDays(from, to) > 0;
    }
}
