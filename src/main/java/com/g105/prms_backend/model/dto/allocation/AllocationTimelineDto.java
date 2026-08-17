package com.g105.prms_backend.model.dto.allocation;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một hàng của biểu đồ timeline nguồn lực: một nhân sự kèm các thanh phân bổ
 * của người đó (BE → FE, chỉ đọc).
 *
 * <p>RESOURCE_MANAGER nhận DTO này ở bước lập kế hoạch/rà soát tải: nhìn theo
 * trục thời gian để thấy ai đang bị chồng nhiều dự án, ai còn trống, trước khi
 * quyết định điều chuyển hay đề xuất giải pháp cho một conflict case.</p>
 *
 * <p>Endpoint: {@code GET /api/allocations/timeline} (yêu cầu quyền
 * RESOURCE_MANAGER).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationTimelineDto {
    private Integer staffId;
    private String staffName;
    /** Tổng % công suất đang bị chiếm của nhân sự này, cộng sẵn ở BE để FE tô
     *  màu cảnh báo khi vượt 100% mà không phải tự cộng lại các thanh. */
    private int totalUtilization;

    /**
     * Phần công suất còn trống so với trần, do backend tính sẵn
     * ({@code 100 - đỉnh tải}, không âm). Có mặt ở đây để giao diện chỉ việc hiển
     * thị — mọi phép tính công suất đều thuộc về EffortCalculationService.
     */
    private int remainingPercent;

    /** Các thanh phân bổ đang hiệu lực, mỗi thanh là một dự án trong một khoảng
     *  thời gian — phần chồng nhau giữa các thanh chính là chỗ sinh xung đột. */
    private List<AssignmentBar> assignments;

    /** Một thanh trên timeline: nhân sự này chiếm bao nhiêu % ở một dự án, từ
     *  ngày nào đến ngày nào. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentBar {
        private Long assignmentId;
        private Long projectId;
        private String projectName;
        private int allocationPercent;
        /**
         * Số giờ kế hoạch tương ứng với {@link #allocationPercent}, suy ngược ra từ
         * phần trăm và khoảng ngày của chính thanh này.
         *
         * <p>Schema chỉ lưu phần trăm, nhưng màn xử lý xung đột lại sửa phân bổ bằng
         * cách nhập SỐ GIỜ (phần trăm là kết quả, không phải thứ nhập tay), nên form
         * cần một giá trị giờ để điền sẵn. Tính lại mỗi lần trả về thay vì lưu thêm cột.
         */
        private java.math.BigDecimal plannedHours;
        /** Ngày đã định dạng sẵn yyyy-MM-dd (chuỗi rỗng nếu chưa có) để FE vẽ
         *  thanh trực tiếp. */
        private String startDate;
        private String endDate;
    }
}