package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** UC-05 request fields: skill/level requested, justification, optional evidence. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSkillRequestRequest {

    @NotNull(message = "Chọn ít nhất một kỹ năng để cập nhật")
    private Integer skillsetId;

    /** Target level mong muốn — BẮT BUỘC (khớp DB target_level_id NOT NULL, UC-05). */
    @NotNull(message = "Chọn level mong muốn cho yêu cầu nâng kỹ năng")
    private Integer requestedLevelId;

    @NotBlank(message = "Lý do là bắt buộc")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String justification;

    @Size(max = 255, message = "Bằng chứng tối đa 255 ký tự")
    private String evidence;
}
