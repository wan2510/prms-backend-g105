package com.g105.prms_backend.model.dto.admin;

import java.math.BigDecimal;

/**
 * Ba tham số quyết định mọi con số phần trăm trong hệ thống, ở dạng ĐANG HIỆU LỰC.
 *
 * <p>ADMIN nhận (BE → FE) ở màn cấu hình hệ thống, khối "Cấu hình tính effort".
 * Endpoint: {@code GET /api/admin/system-config/effort}.
 *
 * <p>Vì sao trả kèm cả giá trị mặc định và cờ {@code fromDatabase}: ADMIN cần phân
 * biệt "hệ thống đang chạy theo số tôi đặt" với "đang chạy theo mặc định của bản
 * triển khai". Thiếu thông tin này thì nhìn một ô hiện số 8 sẽ không biết đó là do
 * ai đặt, và khi cần khôi phục cũng không biết khôi phục về đâu.
 *
 * @param standardHoursPerDay      số giờ chuẩn một ngày công đang áp dụng
 * @param overAllocationThreshold  ngưỡng quá tải đang áp dụng, phần trăm
 * @param planningHorizonDays      độ dài cửa sổ nhìn tới trước đang áp dụng, ngày
 * @param defaultStandardHours     giá trị mặc định trong application.properties
 * @param defaultThreshold         giá trị mặc định trong application.properties
 * @param defaultHorizonDays       giá trị mặc định trong application.properties
 * @param fromDatabase             true khi ADMIN đã lưu cấu hình riêng xuống DB
 */
public record EffortSettingsDto(
        BigDecimal standardHoursPerDay,
        int overAllocationThreshold,
        int planningHorizonDays,
        BigDecimal defaultStandardHours,
        int defaultThreshold,
        int defaultHorizonDays,
        boolean fromDatabase) {
}
