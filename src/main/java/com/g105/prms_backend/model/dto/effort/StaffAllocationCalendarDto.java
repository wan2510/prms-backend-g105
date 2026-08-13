package com.g105.prms_backend.model.dto.effort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * ALLOCATION EFFORT theo NGÀY của một nhân sự — dữ liệu cho màn hình dạng LỊCH
 * (thứ 2 → thứ 6). Khác {@code daily effort} của từng task, đây là TỔNG mức phân
 * bổ (reservation) của tất cả allocation đang chồng nhau trong từng ngày.
 *
 * <p>Ví dụ: pm1 giữ 30% ngày 1–5, pm2 giữ 50% ngày 2–6, pm3 giữ 40% ngày 4–7 →
 * ngày 1 = 30, ngày 2–3 = 80, ngày 4–5 = 120, ngày 6 = 90, ngày 7 = 40. Mỗi ngày
 * được tô XANH nếu tổng ≤ ngưỡng, ĐỎ nếu vượt ngưỡng (conflict).
 *
 * <p>Chỉ trả về NGÀY CÔNG (T2–T6); cuối tuần/ngày lễ bị bỏ ở backend nên giao
 * diện không phải tự lọc. Mọi con số lấy từ {@code EffortCalculationService}
 * (nguồn duy nhất), giao diện KHÔNG tự cộng.
 */
@Data
@Builder
public class StaffAllocationCalendarDto {

    private Integer staffId;
    private String fullName;
    private LocalDate fromDate;
    private LocalDate toDate;
    /** Ngưỡng quá tải (mặc định 100) — ngày có total vượt ngưỡng này là conflict. */
    private BigDecimal overThreshold;

    /** Các dự án xuất hiện trong khoảng — dùng làm HÀNG của lịch (Project A/B/C…). */
    private List<ProjectRef> projects;

    /** Mỗi phần tử là MỘT ngày công, đã tính sẵn tổng + phần theo từng dự án. */
    private List<Day> days;

    @Data
    @Builder
    public static class ProjectRef {
        private Long projectId;
        private String projectName;
    }

    @Data
    @Builder
    public static class Day {
        private LocalDate date;
        /** MONDAY … FRIDAY. */
        private String dayOfWeek;
        /** Tổng Allocation Effort trong ngày (%). */
        private BigDecimal totalPercent;
        /** true = vượt ngưỡng → tô đỏ. */
        private boolean conflict;
        /** Phần đóng góp của từng dự án trong ngày (để dựng các hàng dự án). */
        private List<Cell> cells;
    }

    @Data
    @Builder
    public static class Cell {
        private Long projectId;
        private String projectName;
        private BigDecimal percent;
    }
}
