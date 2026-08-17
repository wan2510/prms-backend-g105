package com.g105.prms_backend.model.dto.resource;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng trong kho nguồn lực (resource inventory) — backend trả về cho
 * RESOURCE_MANAGER và DIRECTOR xem tồn kho nhân sự: ai đang rảnh, ai đang quá
 * tải, có kỹ năng gì.
 *
 * <p>Dùng ở bước tra cứu/khảo sát nguồn lực trước khi phân bổ, qua endpoint
 * {@code GET /api/resources} (có tìm kiếm, lọc theo trạng thái/kỹ năng/phòng
 * ban và phân trang). DTO được bọc trong {@link PaginatedResourceResponse}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceInventoryDto {
    private Integer id;
    private String name;
    private String email;
    /** Thực chất là tên Department của nhân sự; nếu chưa gán team thì trả "Chưa gán Department". */
    private String department;
    /** Vị trí công việc — hiện service chưa điền giá trị nào, FE nhận về null. */
    private String position;
    /** Tên cấp bậc (job level); "Chưa xác định" khi nhân sự chưa được gán level. */
    private String level;
    /** Kỹ năng lấy từ quan hệ nhân sự - skillset, dùng cho bộ lọc theo kỹ năng. */
    private List<String> skills;
    /**
     * Tổng % phân bổ cộng dồn trên tất cả assignment còn hiệu lực, nên có thể
     * vượt 100 — hệ thống cho phép quá tải và chỉ cảnh báo chứ không chặn.
     */
    private int allocationPercent;
    private String currentProject; // null nếu chưa được assign vào project nào
    /**
     * Trạng thái SUY RA tại thời điểm truy vấn (không lưu trong DB), viết
     * thường để khớp bộ lọc của FE: "over" khi tổng phân bổ > 100%,
     * "allocated" khi > 0%, "available" khi chưa có phân bổ nào. Riêng nhân sự
     * có status ON_LEAVE trong DB thì luôn ghi đè thành "on_leave" vì đang nghỉ
     * thì không nhận phân bổ mới được.
     */
    private String status; // "available", "allocated", "over", "on_leave"

    /**
     * Phần công suất còn trống so với trần, do backend tính sẵn
     * ({@code 100 - đỉnh tải}, không âm). Có mặt ở đây để giao diện chỉ việc hiển
     * thị — mọi phép tính công suất đều thuộc về EffortCalculationService.
     */
    private int remainingPercent;

}