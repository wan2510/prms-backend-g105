package com.g105.prms_backend.model.dto.skill;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO chỉ đọc mô tả một yêu cầu cập nhật kỹ năng, gộp cả ba giai đoạn của luồng
 * vào một bản ghi: phần nhân viên khai, phần TL đánh giá, phần HR quyết định.
 *
 * <p>Ai nhận: HR (thấy tất cả), TEAM_LEAD (thấy yêu cầu của team mình) và STAFF
 * (chỉ thấy yêu cầu của chính mình) — phạm vi được controller suy ra từ role.
 * Dùng ở các bước theo dõi/duyệt: {@code GET /api/skill-requests} và
 * {@code GET /api/skill-requests/{id}}, đồng thời là kết quả trả về khi STAFF
 * tạo yêu cầu, khi TL ghi kết quả đánh giá và khi HR ra quyết định.</p>
 *
 * SCR-13/14/15 row shape: staff, skill, current → requested level, result, status.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillRequestDto {

    private Long id;
    private Integer staffId;
    private String staffName;
    private String teamName;

    private Integer skillsetId;
    private String skillName;

    /** Cấp bậc HIỆN TẠI của nhân viên (lấy từ hồ sơ), để người duyệt so với mức đang xin. */
    private String currentLevelName;
    private Integer requestedLevelId;
    private String requestedLevelName;

    /** Phần nhân viên tự trình bày lý do xin nâng kỹ năng. */
    private String justification;
    /** Dẫn chứng kèm theo do nhân viên khai; có thể null. */
    private String evidence;
    /**
     * Trạng thái lấy nguyên từ DB, chỉ nhận các giá trị trong CHECK constraint:
     * PENDING (chờ xử lý) | TESTING | PASSED (HR đã duyệt và áp dụng) |
     * NOT_PASSED (HR từ chối) | CANCELLED.
     *
     * <p>Cạm bẫy khi đọc: TESTING mang HAI ý nghĩa — "đã lên lịch đánh giá" và
     * "TL đã ghi kết quả, chờ HR quyết" — vì DB không có giá trị riêng cho từng
     * bước. Muốn phân biệt phải xem {@code assessedAt}: khác null nghĩa là đã có
     * kết quả đánh giá.</p>
     */
    private String status;

    // Teamlead evaluation (UC-17)
    /** Cấp bậc TL chấm sau buổi đánh giá; null khi chưa đánh giá. */
    private String assessedLevelName;
    private String tlComment;
    /**
     * Khuyến nghị của TL: UPGRADE | NO_CHANGE | NEEDS_TRAINING. Nếu là UPGRADE,
     * HR duyệt mà không chỉ định cấp bậc nào thì hệ thống áp dụng luôn cấp bậc
     * TL đã chấm.
     */
    private String recommendation;
    private String assessedByName;
    /** Mốc TL ghi kết quả; đồng thời là cờ để biết yêu cầu đã qua bước đánh giá hay chưa. */
    private OffsetDateTime assessedAt;

    // HR decision (UC-16)
    /** Nhận xét của HR khi duyệt hoặc từ chối. */
    private String hrComment;
    private String decidedByName;
    /** Mốc HR ra quyết định cuối cùng; null khi yêu cầu chưa khép lại. */
    private OffsetDateTime decidedAt;

    private OffsetDateTime createdAt;
}
