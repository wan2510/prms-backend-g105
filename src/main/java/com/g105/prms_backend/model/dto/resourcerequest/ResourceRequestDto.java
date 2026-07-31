package com.g105.prms_backend.model.dto.resourcerequest;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO cho danh sách/chi tiết Resource Request — KHÔNG trả entity
 * HiringRequest trực tiếp ra ngoài (field quan hệ LAZY như jobPosition/
 * requestedByRm gây lỗi/ vòng lặp khi Jackson serialize).
 *
 * <p>Ai nhận: RESOURCE_MANAGER và DIRECTOR (controller khóa ở mức class cho hai
 * role này). Dùng ở bước xem danh sách/theo dõi
 * ({@code GET /api/resource-requests}, lọc tùy chọn theo status) và làm giá trị
 * trả về ngay sau khi RM tạo phiếu.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceRequestDto {
    private Long id;
    private String requestedByName;
    private String jobPositionName;
    private String jobLevelName;
    /** Số người cần bổ sung. */
    private int quantity;
    /**
     * KHÔNG phải một câu lý do thuần túy mà là chuỗi nhiều dòng gộp bốn thông
     * tin (tiêu đề, độ ưu tiên, hạn cần, kỹ năng chính) cộng phần diễn giải, vì
     * bảng hiring_request không có cột riêng cho từng thứ. FE muốn tách ra hiển
     * thị thì phải parse theo ký tự xuống dòng.
     */
    private String reason; // gồm title/priority/neededBy/justification đã gộp (xem CreateResourceRequestRequest)
    /**
     * Vòng đời phiếu: PENDING khi RM vừa gửi -> APPROVED/REJECTED do Director
     * quyết -> FULFILLED khi HR tuyển đủ; CANCELLED khi RM thu hồi (chỉ thu hồi
     * được lúc còn PENDING).
     */
    private String status; // PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED
    /** Lý do Director kèm theo quyết định; null khi phiếu chưa được xử lý. */
    private String decisionReason;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
