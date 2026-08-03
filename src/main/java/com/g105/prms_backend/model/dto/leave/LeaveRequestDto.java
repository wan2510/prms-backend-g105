package com.g105.prms_backend.model.dto.leave;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-07 row shape: requester, leave period, status, reason (SCR-03/08).
 *
 * <p>DTO đầu ra mô tả một đơn nghỉ phép, backend gửi cho client ở mọi bước của
 * luồng: STAFF xem danh sách đơn của chính mình, RM xem toàn bộ đơn
 * ({@code GET /api/leave-requests}), và trả về sau khi tạo đơn, huỷ đơn hay ra
 * quyết định ({@code POST /api/leave-requests},
 * {@code PATCH /api/leave-requests/{id}/cancel}, {@code .../decision}).
 *
 * <p>Cùng một endpoint danh sách phục vụ hai vai trò với phạm vi dữ liệu khác
 * nhau, nên các field mô tả người xin nghỉ (staff, team) chỉ thực sự có ý nghĩa
 * với người duyệt khi họ nhìn đơn của người khác.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveRequestDto {

    private Long id;
    private Integer staffId;
    private String staffName;
    /** Department của người xin nghỉ; null khi nhân viên chưa được xếp vào team nào. */
    private String teamName;

    private String type;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;

    /**
     * Trạng thái vòng đời của đơn: PENDING (chờ duyệt, còn sửa/huỷ được),
     * CANCELLED (nhân viên tự huỷ khi còn PENDING), REJECTED (bị từ chối) và
     * ACCEPTED khi được duyệt. LƯU Ý: giá trị duyệt lưu trong DB là
     * {@code 'ACCEPTED'}, KHÔNG phải {@code 'APPROVED'} — client so sánh chuỗi
     * phải theo đúng giá trị này.
     */
    private String status;

    /** Lý do người duyệt đưa ra; bắt buộc khi từ chối, có thể null khi duyệt. */
    private String decisionReason;
    /** Người đã ra quyết định; null khi đơn còn PENDING hoặc đã bị huỷ. */
    private String decidedByName;
    /** Thời điểm ra quyết định; null khi đơn chưa được quyết định. */
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
