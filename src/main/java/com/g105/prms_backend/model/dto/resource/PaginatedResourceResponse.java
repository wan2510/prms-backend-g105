package com.g105.prms_backend.model.dto.resource;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Vỏ phân trang cho danh sách kho nguồn lực, backend trả cho RESOURCE_MANAGER
 * và DIRECTOR ở bước tra cứu ({@code GET /api/resources}).
 *
 * <p>Cố tình dùng cấu trúc rút gọn (chỉ content + totalElements) thay vì
 * {@code Page} của Spring, để khớp đúng hình dạng dữ liệu mà FE React đang
 * đọc.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaginatedResourceResponse {
    /** Nhân sự của đúng trang đang xem, đã lọc theo tham số tìm kiếm. */
    private List<ResourceInventoryDto> content;
    /** Tổng số bản ghi SAU khi lọc (không phải tổng nhân sự), để FE dựng thanh phân trang. */
    private long totalElements;
}