package com.g105.prms_backend.model.dto.timesheet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TimesheetDecisionRequest {

    /** APPROVE | REJECT. */
    @NotBlank(message = "decision là bắt buộc (APPROVE/REJECT)")
    private String decision;

    /** Bắt buộc khi REJECT. */
    @Size(max = 500)
    private String rejectReason;
}
