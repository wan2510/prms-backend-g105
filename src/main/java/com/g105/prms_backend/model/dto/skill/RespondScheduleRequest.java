package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** UC-42 request fields: decision (Accept | Decline) + optional reason. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RespondScheduleRequest {

    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "ACCEPT|DECLINE", message = "Quyết định phải là ACCEPT hoặc DECLINE")
    private String decision;

    @Size(max = 300, message = "Lý do tối đa 300 ký tự")
    private String reason;
}
