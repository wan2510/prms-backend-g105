package com.g105.prms_backend.model.dto.allocationrequest;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** SCR-48 — TL chọn ứng viên (trong team) và confirm → sinh allocation. */
@Data
public class ConfirmAllocationReq {
    @NotNull(message = "Cần chọn ứng viên")
    private Integer candidateStaffId;
    private String note;
}
