package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** SCR-49 — PM tạo yêu cầu nguồn lực. */
@Data
public class CreateAllocationRequestReq {
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;
    private Long taskId;               // tuỳ chọn: cần người cho 1 task cụ thể
    private Integer jobPositionId;     // tuỳ chọn
    private Integer jobLevelId;        // tuỳ chọn
    private List<Integer> skillIds;    // tuỳ chọn: kỹ năng yêu cầu
    @NotNull private Integer quantity;
    @NotNull private BigDecimal effortPercent; // 0 < e <= 100
    @NotNull private LocalDate startDate;
    @NotNull private LocalDate endDate;
    private String requestNote;
}
