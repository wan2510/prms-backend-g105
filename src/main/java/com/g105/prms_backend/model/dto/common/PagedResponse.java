package com.g105.prms_backend.model.dto.common;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Vỏ bọc kết quả phân trang dùng chung cho mọi màn hình danh sách (BE → FE).
 *
 * <p>Không gắn với vai trò nào cụ thể: vai trò nhận DTO này phụ thuộc vào
 * endpoint bọc nó — ví dụ HR, RESOURCE_MANAGER và TEAM_LEAD nhận khi tìm kiếm
 * nhân sự tại {@code GET /api/hr/staff/search}.</p>
 *
 * <p>Tồn tại để FE không phải phụ thuộc vào cấu trúc {@code Page} của Spring
 * Data (vốn nhiều field thừa và có thể đổi giữa các phiên bản), và để mọi danh
 * sách trong hệ thống có cùng một khuôn dữ liệu phân trang.</p>
 *
 * @param <T> kiểu DTO của từng phần tử trong trang
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PagedResponse<T> {

    private List<T> content;
    /** Tổng số bản ghi khớp điều kiện lọc trên toàn bộ dữ liệu, không phải số
     *  phần tử của trang hiện tại. */
    private long totalElements;
    private int totalPages;
    /** Số trang hiện tại tính từ 1 để khớp với cách hiển thị của FE — lưu ý
     *  Spring Data đánh số trang từ 0. */
    private int page;
    private int size;

    /**
     * Chuyển một {@code Page} của Spring Data sang khuôn phân trang dùng chung.
     *
     * @param p trang kết quả do repository trả về
     * @return bản phân trang rút gọn cho FE, với số trang đã đổi sang cách đánh
     *         số bắt đầu từ 1
     */
    public static <T> PagedResponse<T> of(org.springframework.data.domain.Page<T> p) {
        return PagedResponse.<T>builder()
                .content(p.getContent())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .page(p.getNumber() + 1)
                .size(p.getSize())
                .build();
    }
}
