package com.g105.prms_backend.model.dto.allocation;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cặp id + tên dự án rút gọn, dùng đổ dữ liệu cho ô chọn dự án trên FE (BE → FE).
 *
 * <p>RESOURCE_MANAGER, PROJECT_MANAGER và DIRECTOR đều nhận DTO này ở bước lọc:
 * chọn dự án trước khi xem danh sách phân bổ hoặc timeline nguồn lực. Cố tình
 * chỉ trả id/tên để danh sách nhẹ, không kéo theo toàn bộ hồ sơ dự án.</p>
 *
 * <p>Endpoint: {@code GET /api/projects} (yêu cầu một trong các quyền
 * RESOURCE_MANAGER, PROJECT_MANAGER, DIRECTOR).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectLookupDto {
    private Long id;
    private String name;
}