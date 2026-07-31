package com.g105.prms_backend.model.dto.skill;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO chỉ đọc mô tả một lịch đánh giá kỹ năng.
 *
 * <p>Ai nhận: TEAM_LEAD (các lịch do chính mình gửi) và STAFF (các lịch gửi cho
 * mình) — {@code GET /api/evaluation-schedules}, lọc tùy chọn theo status.
 * Cũng là giá trị trả về của các bước lập lịch, nhân viên phản hồi và TL thu
 * hồi lịch.</p>
 *
 * UC-15/42 — evaluation schedule row: staff, TL, proposed time, scope, status.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvaluationScheduleDto {

    private Long id;
    /** Null khi TL tự chọn người để đánh giá chứ không xuất phát từ yêu cầu của nhân viên. */
    private Long skillRequestId;
    /** Tên kỹ năng được đánh giá; cũng null trong trường hợp lịch chưa gắn yêu cầu nào. */
    private String skillName;

    private Integer staffId;
    private String staffName;

    private Integer teamLeadId;
    private String teamLeadName;

    /** Thời điểm TL đề xuất buổi đánh giá. */
    private OffsetDateTime proposedTime;
    /** Nội dung sẽ đánh giá, do TL mô tả khi lập lịch. */
    private String scope;
    /**
     * Vòng đời lịch: PENDING (chờ nhân viên phản hồi) -> ACCEPTED (nhân viên
     * nhận lịch, TL mới được ghi kết quả) -> COMPLETED (đã ghi kết quả);
     * DECLINED khi nhân viên từ chối, CANCELLED khi TL thu hồi lịch còn PENDING.
     * Khi DECLINED hoặc CANCELLED, yêu cầu kỹ năng gắn kèm được trả ngược về
     * PENDING để TL có thể hẹn lại lịch khác.
     */
    private String status;
    /** Lý do nhân viên từ chối lịch; chỉ có giá trị khi status là DECLINED. */
    private String declineReason;
    /** Mốc nhân viên phản hồi lịch; null khi lịch vẫn còn chờ. */
    private OffsetDateTime respondedAt;
    private OffsetDateTime createdAt;
}
