package com.g105.prms_backend.model.dto.effort;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một khoảng thời gian mà nhân sự bị chiếm dụng ở một tỉ lệ KHÔNG ĐỔI mỗi ngày.
 *
 * <p>Đây là đơn vị đầu vào duy nhất của thuật toán quét đường trong
 * {@code EffortCalculationService}. Nhờ lớp trung gian này mà thuật toán không
 * phụ thuộc vào việc dữ liệu đến từ bảng nào: hôm nay khối lượng công việc đọc từ
 * bảng {@code task}, mai kia nếu một task được giao cho nhiều người thì chỉ cần
 * đổi chỗ tạo ra {@code EffortInterval}, còn toàn bộ logic tính toán giữ nguyên.
 *
 * @param kind           RESERVATION (nguồn lực PM đã giữ chỗ) hoặc PLANNED_WORK
 *                       (khối lượng công việc đã lập kế hoạch). Hai loại này KHÔNG
 *                       bao giờ được cộng chung vào một chuỗi.
 * @param sourceId       id bản ghi gốc (allocation_id hoặc task_id) để truy vết
 * @param label          nhãn hiển thị cho người dùng (tên task / tên dự án)
 * @param projectId      dự án liên quan, dùng khi so khối lượng với mức giữ chỗ
 *                       của CHÍNH dự án đó
 * @param percentPerDay  tỉ lệ chiếm dụng mỗi ngày công, tính theo phần trăm
 * @param startDate      ngày bắt đầu, tính cả ngày này
 * @param endDate        ngày kết thúc, tính cả ngày này
 */
public record EffortInterval(
        String kind,
        Long sourceId,
        String label,
        Long projectId,
        String projectName,
        BigDecimal percentPerDay,
        LocalDate startDate,
        LocalDate endDate) {

    public static final String KIND_RESERVATION = "RESERVATION";
    public static final String KIND_PLANNED_WORK = "PLANNED_WORK";
}
