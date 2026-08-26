package com.g105.prms_backend.model.dto.conflict;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
/**
 * Kết quả phân tích tải (workload) của một nhân viên, do Backend trả về cho
 * RESOURCE_MANAGER khi RM điều tra một conflict case.
 *
 * <p>Bước trong luồng: sau khi hệ thống sinh conflict case (nhân viên bị phân bổ
 * vượt ngưỡng), RM mở màn hình phân tích để xem người đó đang gánh những dự án
 * nào trước khi đề xuất phương án giải quyết (ResolutionProposal).</p>
 *
 * <p>Endpoint: GET /api/conflicts/analysis/staff/{staffId} — chỉ RESOURCE_MANAGER.</p>
 */
@Data @Builder public class AllocationAnalysisDto {
    /**
     * totalAllocation: tổng % phân bổ của các assignment đang hiệu lực (service
     * cộng dồn allocationPercent). Có thể vượt 100 — đó chính là dấu hiệu
     * over-allocation khiến conflict case được sinh ra.
     * assignments: chi tiết từng phân công góp vào tổng nói trên.
     */
    BigDecimal totalAllocation; List<AssignmentSummary> assignments;
    /** Một dòng phân công đang hiệu lực của nhân viên, để RM đối chiếu thời gian trùng nhau. */
    @Data @Builder public static class AssignmentSummary {
        Long assignmentId; String projectName; LocalDate startDate; LocalDate endDate;
        /**
         * allocationPercent: phần trăm công suất nhân viên dành cho dự án này.
         * status: trạng thái phân công (Active/Confirmed...) — dùng để RM biết
         * phân công nào thực sự đang chiếm tải.
         */
        BigDecimal allocationPercent; String status;
        /**
         * plannedHours: số giờ kế hoạch tương ứng với allocationPercent trên khoảng
         * [startDate, endDate] — dùng để điền sẵn ô "Số giờ kế hoạch" khi RM mở hộp
         * thoại "Sửa phân bổ", giúp chỉnh từ khối lượng hiện tại thay vì nhập lại.
         */
        BigDecimal plannedHours;
    }
}
