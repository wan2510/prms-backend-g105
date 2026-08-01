package com.g105.prms_backend.model.dto.requirement;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * DTO chỉ đọc mô tả một yêu cầu tuyển dụng, do backend trả về cho ba nhóm người
 * xem: RESOURCE_MANAGER (chỉ thấy yêu cầu do chính mình gửi), HR và DIRECTOR
 * (thấy tất cả).
 *
 * <p>Dùng ở mọi bước của luồng tuyển dụng: {@code GET /api/hiring-requirements}
 * để xem danh sách, và là kết quả trả về của cả ba thao tác tạo mới (RM),
 * quyết định ngân sách (DIRECTOR) và cập nhật tiến độ tuyển (HR). Cũng được
 * dùng lại cho dashboard của DIRECTOR.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HiringRequestDto {
    private Long id;
    private String jobPositionName;
    private String jobLevelName;
    /** UC-49 BR-01 / UC-51 detail: required skillsets of the request. */
    private java.util.List<String> requiredSkillNames;
    /** Số người cần tuyển của yêu cầu này. */
    private int quantity;
    /**
     * Chuỗi GỘP nhiều thông tin, không phải chỉ "lý do". Bảng hiring_request
     * không có cột riêng cho tiêu đề, độ ưu tiên, hạn cần người và dự án, nên
     * service nhồi tất cả vào một cột văn bản duy nhất theo dạng nhiều dòng:
     * tiêu đề / "Ưu tiên:" / "Cần trước:" / "Dự án:" / "Lý do:". FE muốn hiển
     * thị từng mục riêng thì phải tự tách chuỗi này theo xuống dòng.
     */
    private String reason;
    /**
     * Vòng đời: PENDING (RM vừa gửi) -> APPROVED/REJECTED (DIRECTOR quyết định)
     * -> FULFILLED (HR đã tuyển đủ); CANCELLED khi RM thu hồi. Giá trị
     * INPROGRESS ghi trong dòng chú thích cũ bên dưới thực tế KHÔNG nằm trong
     * CHECK constraint của bảng nên không bao giờ được ghi xuống DB.
     */
    // PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED | INPROGRESS
    private String status;
    /** Tên RM đã gửi yêu cầu (đã làm phẳng sẵn để FE không phải gọi thêm API). */
    private String requestedByName;
    /** Tên DIRECTOR đã ra quyết định; null khi yêu cầu còn PENDING. */
    private String approvedByDirectorName;
    /** Lý do DIRECTOR duyệt/từ chối; null khi chưa có quyết định. */
    private String decisionReason;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
