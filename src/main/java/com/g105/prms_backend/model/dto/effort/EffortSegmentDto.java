package com.g105.prms_backend.model.dto.effort;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một đoạn thời gian liên tục mà tổng mức chiếm dụng của nhân sự giữ nguyên một
 * giá trị. Là kết quả của thuật toán quét đường.
 *
 * <p>Vì sao trả về ĐOẠN chứ không phải từng ngày: một nhân sự làm hai năm có
 * khoảng 500 ngày công, nhưng số đoạn chỉ bằng số lần có task bắt đầu hoặc kết
 * thúc — thường vài chục. Biểu đồ timeline vẽ trực tiếp từ các đoạn này, và việc
 * tìm điểm quá tải cũng chỉ cần duyệt qua chúng.
 *
 * <p>Các đoạn chỉ gồm ngày nghỉ đã bị loại bỏ, nên mọi đoạn trả về đều chứa ít
 * nhất một ngày công. Tuy vậy bản thân đoạn vẫn có thể bao trùm cuối tuần nằm
 * giữa — giao diện cần bỏ qua các ngày đó khi hiển thị theo ngày.
 *
 * @param fromDate    ngày đầu của đoạn, tính cả ngày này
 * @param toDate      ngày cuối của đoạn, tính cả ngày này
 * @param percent     mức chiếm dụng mỗi ngày công trong đoạn, đơn vị phần trăm
 * @param workingDays số ngày công thực sự nằm trong đoạn
 */
public record EffortSegmentDto(
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal percent,
        int workingDays) {
}
