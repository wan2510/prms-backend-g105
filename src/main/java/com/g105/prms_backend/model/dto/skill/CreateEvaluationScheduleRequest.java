package com.g105.prms_backend.model.dto.skill;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body do TEAM_LEAD gửi để mở một lịch đánh giá kỹ năng cho thành viên trong
 * team mình: {@code POST /api/evaluation-schedules} (chỉ role TEAM_LEAD).
 *
 * <p>Vị trí trong luồng: bước giữa, sau khi có yêu cầu cập nhật kỹ năng đang
 * chờ. Lịch tạo ra ở trạng thái PENDING và nhân viên phải phản hồi
 * ACCEPT/DECLINE trước khi TL được ghi kết quả.</p>
 *
 * <p>Ràng buộc nghiệp vụ được kiểm ở service: nhân viên phải thuộc team của TL
 * đang gọi, thời gian đề xuất phải ở tương lai, và mỗi nhân viên chỉ được có
 * TỐI ĐA MỘT lịch PENDING để không bị mời đánh giá chồng chéo.</p>
 *
 * UC-15 request fields: staff member, proposed date/time, evaluation scope.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateEvaluationScheduleRequest {

    @NotNull(message = "Nhân viên là bắt buộc")
    private Integer staffId;

    /**
     * Có thể bỏ trống, và điều đó quyết định hình thái của cả lịch đánh giá:
     * <ul>
     *   <li>Có giá trị: lịch gắn với yêu cầu do nhân viên tự gửi; yêu cầu đó
     *       phải đang PENDING và bị chuyển sang TESTING ngay khi lập lịch.</li>
     *   <li>Bỏ trống: TL chủ động chọn người để đánh giá, chưa có yêu cầu nào.
     *       Khi đó lúc ghi kết quả bắt buộc phải gửi kèm skillsetId để hệ thống
     *       tạo bản ghi yêu cầu tương ứng.</li>
     * </ul>
     * Optional: link to the pending SkillUpdateRequest being evaluated.
     */
    private Long skillRequestId;

    /** Bắt buộc và phải ở tương lai — không thể hẹn đánh giá vào thời điểm đã qua. */
    @NotNull(message = "Thời gian đề xuất là bắt buộc")
    private OffsetDateTime proposedTime;

    /** Bắt buộc: nội dung sẽ đánh giá, để nhân viên biết mình cần chuẩn bị gì trước khi nhận lịch. */
    @NotBlank(message = "Phạm vi đánh giá là bắt buộc")
    @Size(max = 500, message = "Phạm vi đánh giá tối đa 500 ký tự")
    private String scope;
}
