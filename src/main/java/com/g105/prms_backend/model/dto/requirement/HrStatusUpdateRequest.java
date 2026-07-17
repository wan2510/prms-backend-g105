package com.g105.prms_backend.model.dto.requirement;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class HrStatusUpdateRequest {
    @NotBlank
    @Pattern(regexp = "INPROGRESS|FULFILLED|CANCELLED", message = "status không hợp lệ")
    private String status;
}
