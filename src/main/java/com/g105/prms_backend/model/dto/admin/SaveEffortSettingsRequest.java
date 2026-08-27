package com.g105.prms_backend.model.dto.admin;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * ADMIN gửi (FE → BE) để đổi ba tham số của mô hình tính effort.
 * Endpoint: {@code PUT /api/admin/system-config/effort} (yêu cầu quyền ADMIN).
 *
 * <p>Tách khỏi {@code SaveSystemConfigRequest} chứ không gộp chung: khối kia bắt
 * buộc phải có tên organization của Azure DevOps, gộp vào sẽ thành ra muốn đổi số
 * giờ chuẩn lại phải khai báo cả tích hợp Azure — hai việc không liên quan gì nhau.
 */
@Data
public class SaveEffortSettingsRequest {

    /**
     * Số giờ làm việc tiêu chuẩn của một ngày công.
     *
     * <p>Chặn trong khoảng 1–24 theo đúng nghĩa vật lý của một ngày. Đây là MẪU SỐ
     * của công thức effort, nên đặt sai một chút là toàn bộ phần trăm trong hệ thống
     * lệch theo: hạ từ 8 xuống 4 sẽ làm mọi task đang có nhân đôi phần trăm và có
     * thể đẩy hàng loạt nhân sự sang trạng thái quá tải ngay lập tức.
     */
    @NotNull(message = "Số giờ chuẩn một ngày công là bắt buộc")
    @DecimalMin(value = "1", message = "Số giờ chuẩn phải từ 1 trở lên")
    @DecimalMax(value = "24", message = "Số giờ chuẩn không vượt quá 24")
    private BigDecimal standardHoursPerDay;

    /**
     * Ngưỡng coi là quá tải. Cho phép vượt 100 vì một số nơi chấp nhận mức chịu tải
     * cao hơn danh nghĩa trước khi coi là xung đột; chặn trên 200 để ngưỡng vẫn còn
     * ý nghĩa cảnh báo.
     */
    @NotNull(message = "Ngưỡng quá tải là bắt buộc")
    @Min(value = 50, message = "Ngưỡng quá tải phải từ 50% trở lên")
    @Max(value = 200, message = "Ngưỡng quá tải không vượt quá 200%")
    private Integer overAllocationThreshold;

    /**
     * Độ dài cửa sổ nhìn tới trước khi tính đỉnh tải. Quá ngắn thì bỏ sót việc sắp
     * tới, quá dài thì một task tận cuối năm sau cũng bị tính vào mức bận hôm nay.
     */
    @NotNull(message = "Cửa sổ lập kế hoạch là bắt buộc")
    @Min(value = 7, message = "Cửa sổ lập kế hoạch phải từ 7 ngày trở lên")
    @Max(value = 730, message = "Cửa sổ lập kế hoạch không vượt quá 730 ngày")
    private Integer planningHorizonDays;
}
