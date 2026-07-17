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

/** UC-15 request fields: staff member, proposed date/time, evaluation scope. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateEvaluationScheduleRequest {

    @NotNull(message = "Nhân viên là bắt buộc")
    private Integer staffId;

    /** Optional: link to the pending SkillUpdateRequest being evaluated. */
    private Long skillRequestId;

    @NotNull(message = "Thời gian đề xuất là bắt buộc")
    private OffsetDateTime proposedTime;

    @NotBlank(message = "Phạm vi đánh giá là bắt buộc")
    @Size(max = 500, message = "Phạm vi đánh giá tối đa 500 ký tự")
    private String scope;
}
