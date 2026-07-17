package com.g105.prms_backend.model.dto.requirement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class HiringDecisionRequest {
    @NotBlank
    @Pattern(regexp = "APPROVED|REJECTED", message = "decision phải là APPROVED hoặc REJECTED")
    private String decision;

    private String reason;
}
