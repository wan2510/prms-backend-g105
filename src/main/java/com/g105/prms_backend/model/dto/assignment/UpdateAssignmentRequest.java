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
    /** Phần công suất mới; thay đổi giá trị này sẽ làm tổng tải của nhân sự
     *  trong các khoảng thời gian giao nhau tăng/giảm theo, nên đây là cần gạt
     *  chính để xử lý tình trạng quá tải. */
    private BigDecimal allocationPercent;
}