package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.g105.prms_backend.exception.AppException;

/**
 * Unit test cho {@link WorkingDayService} — nguồn định nghĩa "ngày công" duy
 * nhất của hệ thống, mọi phép tính effort đều đi qua đây nên các trường hợp
 * biên (khoảng ngày đảo ngược, ngày lễ, cấu hình sai định dạng, khoảng ngày
 * phi lý) cần được khoá chặt bằng test.
 *
 * <p>Không dùng Mockito vì service không có dependency (repository) nào cả —
 * chỉ có 1 field {@code @Value} cần gán tay qua {@link ReflectionTestUtils}
 * rồi tự gọi {@code parseHolidays()} (vì {@code @PostConstruct} không tự chạy
 * khi tạo instance bằng {@code new} ngoài context Spring).
 */
class WorkingDayServiceTest {

    private WorkingDayService service;

    private void initWithHolidays(String holidayConfig) {
        service = new WorkingDayService();
        ReflectionTestUtils.setField(service, "holidayConfig", holidayConfig);
        ReflectionTestUtils.invokeMethod(service, "parseHolidays");
    }

    @Nested
    class ParseHolidays {

        @Test
        void whenConfigEmpty_onlyWeekendExcluded() {
            initWithHolidays("");

            // Thứ Tư thường (không lễ) -> vẫn là ngày công dù config rỗng.
            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 7))).isTrue();
        }

        @Test
        void whenConfigNull_treatedAsEmpty() {
            initWithHolidays(null);

            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 7))).isTrue();
        }

        @Test
        void whenConfigHasValidDates_parsesAndExcludesThem() {
            initWithHolidays("2026-01-01, 2026-04-30 ,2026-05-01");

            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 1))).isFalse();
            assertThat(service.isWorkingDay(LocalDate.of(2026, 4, 30))).isFalse();
            assertThat(service.isWorkingDay(LocalDate.of(2026, 5, 1))).isFalse();
        }

        @Test
        void whenConfigHasInvalidDateFormat_throwsIllegalStateException() {
            service = new WorkingDayService();
            ReflectionTestUtils.setField(service, "holidayConfig", "2026-13-99");

            // Chủ ý: hỏng lúc khởi động app để phát hiện ngay, không âm thầm bỏ qua.
            assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "parseHolidays"))
                .hasCauseInstanceOf(java.time.format.DateTimeParseException.class);
        }
    }

    @Nested
    class IsWorkingDay {

        @BeforeEach
        void setUp() {
            initWithHolidays("2026-01-01");
        }

        @Test
        void whenDateNull_returnsFalse() {
            assertThat(service.isWorkingDay(null)).isFalse();
        }

        @Test
        void whenSaturday_returnsFalse() {
            // 2026-01-03 là thứ Bảy.
            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 3))).isFalse();
        }

        @Test
        void whenSunday_returnsFalse() {
            // 2026-01-04 là Chủ nhật.
            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 4))).isFalse();
        }

        @Test
        void whenHoliday_returnsFalse() {
            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 1))).isFalse();
        }

        @Test
        void whenNormalWeekday_returnsTrue() {
            // 2026-01-07 là thứ Tư, không phải lễ.
            assertThat(service.isWorkingDay(LocalDate.of(2026, 1, 7))).isTrue();
        }
    }

    @Nested
    class CountWorkingDays {

        @BeforeEach
        void setUp() {
            initWithHolidays("2026-01-01");
        }

        @Test
        void whenFromOrToNull_returnsZero() {
            assertThat(service.countWorkingDays(null, LocalDate.of(2026, 1, 10))).isZero();
            assertThat(service.countWorkingDays(LocalDate.of(2026, 1, 1), null)).isZero();
        }

        @Test
        void whenToBeforeFrom_returnsZero() {
            assertThat(service.countWorkingDays(
                LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 1))).isZero();
        }

        @Test
        void whenSingleWeekday_returnsOne() {
            LocalDate wed = LocalDate.of(2026, 1, 7);
            assertThat(service.countWorkingDays(wed, wed)).isEqualTo(1);
        }

        @Test
        void whenSingleWeekend_returnsZero() {
            LocalDate sat = LocalDate.of(2026, 1, 3);
            assertThat(service.countWorkingDays(sat, sat)).isZero();
        }

        @Test
        void wholeWeekMinusWeekendAndHoliday() {
            // 2026-01-01 (Thứ Năm, LỄ) -> 2026-01-07 (Thứ Tư):
            // T5(lễ,loại) T6(công) T7(cuối tuần,loại) CN(cuối tuần,loại) T2(công) T3(công) T4(công)
            // = 4 ngày công.
            int result = service.countWorkingDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 7));
            assertThat(result).isEqualTo(4);
        }

        @Test
        void whenSpanExceedsMaxLimit_throwsAppExceptionBadRequest() {
            // ~20 năm+ (MAX_SPAN_DAYS = 7400 ngày) -> chặn dữ liệu hỏng kiểu due_date=9999-12-31.
            LocalDate from = LocalDate.of(2000, 1, 1);
            LocalDate to = from.plusDays(8000);

            assertThatThrownBy(() -> service.countWorkingDays(from, to))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenSpanWithinLimit_doesNotThrow() {
            LocalDate from = LocalDate.of(2020, 1, 1);
            LocalDate to = from.plusDays(7000);

            // Không nên ném exception; chỉ cần chạy xong là đủ, không so đúng số cụ thể
            // (không phụ thuộc thuật toán đếm lịch phức tạp ở test này).
            int result = service.countWorkingDays(from, to);
            assertThat(result).isPositive();
        }
    }

    @Nested
    class HasWorkingDay {

        @BeforeEach
        void setUp() {
            initWithHolidays("");
        }

        @Test
        void whenRangeHasAtLeastOneWeekday_returnsTrue() {
            assertThat(service.hasWorkingDay(
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5))).isTrue(); // Thứ Hai
        }

        @Test
        void whenRangeIsPureWeekend_returnsFalse() {
            assertThat(service.hasWorkingDay(
                LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4))).isFalse(); // T7-CN
        }
    }
}
