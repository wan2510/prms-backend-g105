package com.g105.prms_backend.model.dto.assignment;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Data;

/**
 * Payload điều chỉnh một phân công đang tồn tại: co giãn khoảng thời gian hoặc
 * tăng/giảm phần trăm công suất, vẫn giữ nguyên người và dự án.
 *
 * <p>RESOURCE_MANAGER gửi (FE → BE), ở bước cân đối tải sau khi phân bổ đã có
 * hiệu lực — ví dụ giảm effort của một người đang quá tải để gỡ một conflict
 * case, hoặc kéo dài phân công khi dự án gia hạn.</p>
 *
 * <p>Endpoint: {@code PATCH /api/assignments/{assignmentId}} — cả controller
 * yêu cầu quyền RESOURCE_MANAGER.</p>
 *
 * <p>Cả ba field đều tuỳ chọn theo đúng ngữ nghĩa PATCH: field nào null thì giữ
 * nguyên giá trị cũ, nên FE gửi được đúng phần muốn đổi mà không cần dựng lại
 * toàn bộ bản ghi.</p>
 */
@Data
public class UpdateAssignmentRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    /**
     * Số GIỜ kế hoạch mới cho phân công này. Thay cho ô "% phân bổ" nhập tay
     * trước đây: phần trăm là kết quả của công thức giờ / (ngày công × 8) nên
     * không được nhập trực tiếp, nếu không thì cùng một khái niệm có hai nguồn
     * giá trị và hai nguồn đó sẽ lệch nhau.
     *
     * <p>Service quy đổi ra phần trăm dựa trên khoảng ngày SAU KHI đã áp dụng
     * {@link #startDate}/{@link #endDate} của chính lần cập nhật này — kéo dài
     * thời gian mà giữ nguyên số giờ thì phần trăm mỗi ngày giảm xuống, đúng với
     * cách người xử lý quá tải vẫn nghĩ.
     */
    private BigDecimal plannedHours;
}