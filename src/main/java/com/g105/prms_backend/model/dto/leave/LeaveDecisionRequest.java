package com.g105.prms_backend.model.dto.leave;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-08 request fields: decision APPROVE | REJECT. SCR-08: rejection requires a
 * reason (validated in service because it is conditional on the decision).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveDecisionRequest {

    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "APPROVE|REJECT", message = "Quyết định phải là APPROVE hoặc REJECT")
    private String decision;

    @Size(max = 300, message = "Lý do tối đa 300 ký tự")
    private String reason;
}
