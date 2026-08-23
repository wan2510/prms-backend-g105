package com.g105.prms_backend.model.dto.conflict;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Hồ sơ một vụ xung đột nguồn lực (conflict case) mà Backend trả về cho màn hình
 * danh sách/chi tiết xung đột.
 *
 * <p>Người nhận: RESOURCE_MANAGER, PROJECT_MANAGER, TEAM_LEAD (chỉ thấy vụ việc
 * liên quan tới dự án/team của mình), HR và DIRECTOR xem toàn bộ.</p>
 *
 * <p>Bước trong luồng: dùng xuyên suốt vòng đời vụ việc — từ lúc hệ thống phát
 * hiện nhân viên bị phân bổ vượt ngưỡng (hoặc STAFF tự báo cáo), qua giai đoạn RM
 * phân tích, các bên đề xuất và bỏ phiếu, cho tới khi đóng hoặc đẩy lên DIRECTOR.</p>
 *
 * <p>Endpoint: GET /api/conflicts, GET /api/conflicts/{id},
 * GET /api/conflicts/dashboard/recent-conflicts và trả về sau POST /api/conflicts/raise-flag.</p>
 */
@Data
@Builder
public class ConflictCaseDto {
    Long caseId;
    String affectedStaffName;
    Integer affectedStaffId;
    /** Loại xung đột: OVER_ALLOCATION | SCHEDULE_OVERLAP | SKILL_MISMATCH | LEAVE_CONFLICT | OTHER. */
    String conflictType;
    /** Tên các dự án nhân viên đang tham gia — để các bên biết ai đang tranh chấp nguồn lực. */
    List<String> involvedProjects;
    /**
     * Vòng đời vụ việc: DETECTED (mới phát hiện) -> ANALYSING (RM đang phân tích,
     * lúc này mới cho đề xuất phương án) -> RAISING (đã đẩy lên DIRECTOR) hoặc
     * CLOSED (đã đóng). Khi CLOSED/RAISING thì mọi thao tác vote/phản hồi bị khoá.
     */
    String status;
    OffsetDateTime detectedAt;
    /** Nhận định của RM sau khi phân tích tải, làm căn cứ cho các phương án đề xuất. */
    String rmAnalysis;
    /** Tổng % phân bổ hiện tại của nhân viên (cộng dồn các assignment đang hiệu lực); >100 là quá tải. */
    BigDecimal currentAllocationPercent;
    /** Các phương án giải quyết đã đề xuất, kèm kết quả bỏ phiếu, sắp xếp theo thời gian tạo. */
    List<ProposalDto> proposals;

    /**
     * FINAL DECISION đã chốt (Resolution Type), null nếu chưa chốt. Khi khác null,
     * FE khoá các hành động không khớp theo {@link #finalDecisionAction}.
     */
    String finalDecisionType;
    /** Hành động được phép ứng với Final Decision: EDIT_ALLOCATION | CHANGE_STAFF | TRAINING | NONE. */
    String finalDecisionAction;
    /** Nguồn quyết định: NORMAL (thống nhất thường) | DIRECTOR (escalation). */
    String finalDecisionSource;
    /** Người chốt Final Decision. */
    String finalDecisionByName;
    OffsetDateTime finalDecisionAt;
}
