package com.g105.prms_backend.model.dto.effort;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Kết quả quy đổi "số giờ kế hoạch → %effort" trả về cho form đang nhập dở.
 *
 * <p>Vì sao tồn tại: %effort là giá trị TÍNH RA, không được nhập tay, nhưng người
 * dùng vẫn cần thấy ngay con số mình sắp tạo ra trong lúc gõ. Nếu để giao diện tự
 * nhân chia thì công thức bị nhân bản ở hai nơi và sẽ lệch nhau ngay lần đầu quy
 * tắc ngày công thay đổi. Endpoint này để giao diện HỎI backend thay vì tự tính.
 *
 * <p>Ai gọi: mọi role đã đăng nhập, ở các form có nhập giờ kế hoạch (PM tạo yêu
 * cầu nguồn lực, Department Lead gán người vào dự án).
 * Endpoint: {@code GET /api/effort/preview}.
 *
 * @param fromDate            ngày đầu khoảng được hỏi
 * @param toDate              ngày cuối khoảng được hỏi
 * @param workingDays         số ngày công trong khoảng (mẫu số của công thức)
 * @param standardHoursPerDay số giờ quy ước của một ngày công
 * @param maxPlannedHours     số giờ tương ứng mốc 100% — trần của một người
 * @param plannedHours        số giờ người dùng đang nhập
 * @param effortPercent       phần trăm mỗi ngày công tương ứng
 * @param exceedsCapacity     true khi vượt trần; form phải chặn trước khi gửi
 */
public record EffortPreviewDto(
        LocalDate fromDate,
        LocalDate toDate,
        int workingDays,
        BigDecimal standardHoursPerDay,
        BigDecimal maxPlannedHours,
        BigDecimal plannedHours,
        BigDecimal effortPercent,
        boolean exceedsCapacity) {
}
