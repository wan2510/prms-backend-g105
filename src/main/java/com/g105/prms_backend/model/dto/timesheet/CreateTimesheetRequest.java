package com.g105.prms_backend.model.dto.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateTimesheetRequest {

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotNull(message = "Ngày làm việc là bắt buộc")
    private LocalDate workDate;

    @NotNull(message = "Số giờ là bắt buộc")
    @DecimalMin(value = "0.0", inclusive = false, message = "Số giờ phải lớn hơn 0")
    @DecimalMax(value = "24.0", message = "Số giờ không vượt quá 24")
    private BigDecimal loggedHours;

    @Size(max = 500)
    private String note;
}
