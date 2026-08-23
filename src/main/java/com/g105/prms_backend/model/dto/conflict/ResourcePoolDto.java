package com.g105.prms_backend.model.dto.conflict;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng trong bảng "kho nguồn lực" hiển thị nhanh trên trang chủ của
 * RESOURCE_MANAGER (service chỉ lấy 10 nhân sự đầu tiên).
 *
 * <p>Bước trong luồng: RM xem lướt tình trạng tải của nhân sự trước khi phân bổ
 * cho yêu cầu mới hoặc trước khi xử lý một conflict case.</p>
 *
 * <p>Endpoint: GET /api/conflicts/dashboard/resource-pool — chỉ RESOURCE_MANAGER.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourcePoolDto {

    private Long id;
    private String name;
    /** Tên vị trí công việc (job position); trả về "—" nếu hồ sơ chưa gán. */
    private String role;
    /** Tên cấp bậc (job level); trả về "—" nếu hồ sơ chưa gán. */
    private String level;
    /** Dự án đầu tiên nhân viên đang tham gia; "—" nếu đang rảnh. */
    private String project;
    /**
     * Tình trạng tải tính từ tổng % phân bổ đang hiệu lực:
     * "available" (0%), "allocated" (1–100%), "over" (>100% — quá tải).
     */
    private String status;
}
