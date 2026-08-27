package com.g105.prms_backend.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.effort.EffortPreviewDto;
import com.g105.prms_backend.service.EffortCalculationService;

import lombok.RequiredArgsConstructor;

/**
 * Quy đổi giờ kế hoạch ra %effort cho các form đang nhập dở.
 *
 * <p>Chỉ ĐỌC và không đụng tới dữ liệu nào: nhận số giờ cùng khoảng ngày, trả về
 * phần trăm mà hệ thống sẽ sinh ra nếu người dùng bấm lưu. Nhờ vậy giao diện hiển
 * thị được con số ngay trong lúc gõ mà không phải nhân bản công thức — mọi %effort
 * trong hệ thống vẫn chỉ ra đời từ {@link EffortCalculationService}.
 *
 * <p>Mở cho mọi role đã đăng nhập vì đây là một phép tính thuần tuý trên tham số
 * người gọi tự truyền vào, không đọc dữ liệu của bất kỳ nhân sự nào.
 */
@RestController
@RequestMapping("/api/effort")
@RequiredArgsConstructor
public class EffortPreviewController {

    private final EffortCalculationService effortCalc;

    /**
     * @param plannedHours số giờ dự kiến cho MỘT người trong khoảng
     * @param from         ngày bắt đầu
     * @param to           ngày kết thúc
     * @return số ngày công, trần giờ và phần trăm tương ứng
     * @throws AppException khi ngày kết thúc trước ngày bắt đầu
     */
    @GetMapping("/preview")
    @PreAuthorize("isAuthenticated()")
    public EffortPreviewDto preview(
            @RequestParam BigDecimal plannedHours,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from)) {
            throw new AppException("Ngày kết thúc phải sau hoặc bằng ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
        BigDecimal std = effortCalc.standardHoursPerDay();
        BigDecimal capacity = effortCalc.maxPlannedHours(from, to);
        BigDecimal percent = effortCalc.forDisplay(effortCalc.effortPercentOf(plannedHours, from, to));
        // Số ngày công = trần giờ / số giờ chuẩn (std có thể lẻ, vd 8.5). Suy ra bằng
        // phép chia BigDecimal rồi làm tròn, thay cho phép chia nguyên trước đây.
        int workingDays = std.signum() > 0
                ? capacity.divide(std, 0, RoundingMode.HALF_UP).intValue()
                : 0;
        // Trả cả trường hợp vượt trần thay vì ném lỗi: form cần hiện cảnh báo ngay
        // trong lúc gõ chứ không phải chỉ khi bấm lưu.
        return new EffortPreviewDto(
                from, to,
                workingDays,
                std,
                capacity,
                plannedHours,
                percent,
                plannedHours != null && plannedHours.compareTo(capacity) > 0);
    }
}
