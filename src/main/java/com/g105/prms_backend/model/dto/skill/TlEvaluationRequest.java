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

/** UC-17 request fields: assessed skill/level, comments, recommendation. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TlEvaluationRequest {

    @NotNull(message = "Nhập kết quả đánh giá trước khi gửi")
    private Integer assessedLevelId;

    /**
     * Required only when the schedule was created by selecting a team member
     * directly (UC-15 step 1 variant) and is therefore not linked to an existing
     * SkillUpdateRequest: identifies the skill the evaluation refers to so the
     * result can be routed to HR (UC-17 BR-01).
     */
    private Integer skillsetId;

    @NotBlank(message = "Nhận xét đánh giá là bắt buộc")
    @Size(max = 500, message = "Nhận xét tối đa 500 ký tự")
    private String comments;

    @NotBlank(message = "Nhập khuyến nghị trước khi gửi")
    @Pattern(regexp = "UPGRADE|NO_CHANGE|NEEDS_TRAINING",
            message = "Khuyến nghị phải là UPGRADE, NO_CHANGE hoặc NEEDS_TRAINING")
    private String recommendation;
}
