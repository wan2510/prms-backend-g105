package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body do HR gửi để chốt một yêu cầu cập nhật kỹ năng:
 * {@code PATCH /api/skill-requests/{id}/decision} (chỉ role HR).
 *
 * <p>Vị trí trong luồng: BƯỚC CUỐI. HR quyết được trong hai tình huống — yêu
 * cầu còn PENDING (duyệt thẳng, không cần qua đánh giá) hoặc đã có kết quả
 * đánh giá của TL. Yêu cầu mới chỉ được lên lịch mà chưa có kết quả thì bị
 * chặn (409).</p>
 *
 * <p>Duyệt không chỉ đổi trạng thái: hệ thống gắn luôn kỹ năng vào hồ sơ nhân
 * viên và có thể cập nhật cấp bậc của họ, nên đây là thao tác có tác dụng
 * phụ lên dữ liệu nhân sự.</p>
 *
 * UC-16 request fields: Decision (Approve and apply | Reject), new
 * skillset/level reference when approving, optional HR comment.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrSkillDecisionRequest {

    /**
     * Chỉ nhận APPROVE/REJECT — là hành động, không phải trạng thái lưu trong
     * DB; service quy đổi sang PASSED (duyệt) hoặc NOT_PASSED (từ chối) cho
     * khớp CHECK constraint của bảng.
     */
    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "APPROVE|REJECT", message = "Quyết định phải là APPROVE hoặc REJECT")
    private String decision;

    /**
     * Cấp bậc HR muốn áp cho nhân viên khi duyệt. Bỏ trống là hợp lệ và có ý
     * nghĩa riêng: hệ thống lần lượt lấy cấp bậc TL đã chấm (khi TL khuyến nghị
     * UPGRADE), rồi mới đến cấp bậc nhân viên xin; nếu vẫn không suy ra được
     * thì giữ nguyên cấp bậc cũ. Nhờ vậy HR chỉ phải điền khi muốn ghi đè
     * khuyến nghị của TL.
     *
     * JobLevel to apply when approving a level change. Defaults to the TL-assessed
     * level, then to the requested level, when omitted.
     */
    private Integer newLevelId;

    /** Nhận xét của HR, hiển thị lại cho nhân viên hiểu vì sao được duyệt/bị từ chối. */
    @Size(max = 300, message = "Nhận xét tối đa 300 ký tự")
    private String hrComment;
}
