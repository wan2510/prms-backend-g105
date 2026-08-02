package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body do TEAM_LEAD gửi để ghi kết quả sau buổi đánh giá kỹ năng:
 * {@code POST /api/evaluation-schedules/{id}/result} (chỉ role TEAM_LEAD, và
 * chỉ với lịch do chính mình gửi).
 *
 * <p>Vị trí trong luồng: bước áp chót. Lịch phải đang ở trạng thái ACCEPTED
 * (nhân viên đã nhận lịch) thì mới ghi được kết quả, và mỗi lịch chỉ ghi kết
 * quả MỘT lần. Sau khi ghi, lịch chuyển COMPLETED và yêu cầu kỹ năng được đẩy
 * sang cho HR ra quyết định cuối cùng.</p>
 *
 * UC-17 request fields: assessed skill/level, comments, recommendation.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TlEvaluationRequest {

    /** Bắt buộc: cấp bậc TL chấm được, phải là JobLevel còn active vì HR sẽ áp thẳng lên hồ sơ nhân viên. */
    @NotNull(message = "Nhập kết quả đánh giá trước khi gửi")
    private Integer assessedLevelId;

    /**
     * Bắt buộc CÓ ĐIỀU KIỆN nên không đánh @NotNull được: chỉ cần khi lịch
     * đánh giá không gắn với yêu cầu kỹ năng nào (TL tự chọn người). Khi đó
     * service dùng nó để tạo mới bản ghi yêu cầu làm chỗ neo cho kết quả; thiếu
     * thì trả 400.
     *
     * Required only when the schedule was created by selecting a team member
     * directly (UC-15 step 1 variant) and is therefore not linked to an existing
     * SkillUpdateRequest: identifies the skill the evaluation refers to so the
     * result can be routed to HR (UC-17 BR-01).
     */
    private Integer skillsetId;

    /** Bắt buộc: HR chỉ có nhận xét này để hiểu vì sao TL chấm mức đó. */
    @NotBlank(message = "Nhận xét đánh giá là bắt buộc")
    @Size(max = 500, message = "Nhận xét tối đa 500 ký tự")
    private String comments;

    /**
     * Khuyến nghị của TL, giới hạn ba giá trị cố định để HR xử lý tự động được:
     * UPGRADE (nên nâng cấp bậc) | NO_CHANGE (giữ nguyên) | NEEDS_TRAINING
     * (cần đào tạo thêm). Riêng UPGRADE có hệ quả: nếu HR duyệt mà không chỉ
     * định cấp bậc mới, hệ thống lấy luôn cấp bậc TL đã chấm để áp cho nhân viên.
     */
    @NotBlank(message = "Nhập khuyến nghị trước khi gửi")
    @Pattern(regexp = "UPGRADE|NO_CHANGE|NEEDS_TRAINING",
            message = "Khuyến nghị phải là UPGRADE, NO_CHANGE hoặc NEEDS_TRAINING")
    private String recommendation;
}
