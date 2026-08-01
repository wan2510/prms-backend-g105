package com.g105.prms_backend.model.dto.escalation;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Hồ sơ escalation case do Backend trả về, gộp sẵn thông tin của conflict case gốc
 * để người xem không phải gọi thêm API.
 *
 * <p>Người nhận: RESOURCE_MANAGER (người lập và người thực thi) và DIRECTOR (người
 * quyết định). Dùng ở cả 3 bước: lúc lập hồ sơ, lúc Director ra quyết định và lúc
 * RM báo cáo đã thực thi.</p>
 *
 * <p>Endpoint: GET /api/escalations, GET /api/escalations/{id}, và là kết quả trả về
 * của POST /api/escalations, POST /api/escalations/{id}/decision,
 * POST /api/escalations/{id}/implement.</p>
 */
@Data @Builder public class EscalationDto {
    Long escalationId;
    /** Vụ xung đột gốc — escalation được lưu ở bảng riêng nên cần khoá này để lần ngược về. */
    Long conflictCaseId;
    /** Nhân viên bị ảnh hưởng, lấy từ conflict case gốc. */
    String affectedStaffName;
    /** RM đã lập hồ sơ escalation này. */
    String submittedByName;
    /** Các dự án nhân viên đang tham gia — bối cảnh để Director cân nhắc. */
    List<String> involvedProjects;
    String finalAnalysis;
    String recommendedOption;
    /** Mô tả gốc của vụ xung đột (do hệ thống sinh hoặc do nhân viên tự báo). */
    String conflictDescription;
    /** Phán quyết của Director; null nghĩa là chưa quyết định, khi đó RM chưa được thực thi. */
    String directorDecision;
    OffsetDateTime createdAt;
    /** Thời điểm Director chốt quyết định. */
    OffsetDateTime decidedAt;
    /**
     * Vòng đời hồ sơ: PENDING (chờ Director) -> DECIDED (đã có phán quyết) ->
     * CLOSED (RM đã thực thi xong; conflict case gốc cũng được đóng theo).
     */
    String status;
}
