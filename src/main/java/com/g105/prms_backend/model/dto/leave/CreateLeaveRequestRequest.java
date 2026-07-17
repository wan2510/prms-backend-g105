package com.g105.prms_backend.model.dto.leave;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** UC-09 request fields: leave type, start date, end date, reason (SCR-03 modal). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateLeaveRequestRequest {

    @NotBlank(message = "Loại nghỉ phép là bắt buộc")
    @Pattern(regexp = "Annual|Sick|Unpaid|Maternity|Paternity|Compassionate|Other",
            message = "Loại nghỉ phép không hợp lệ")
    private String type;

    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "Ngày kết thúc là bắt buộc")
    private LocalDate endDate;

    @NotBlank(message = "Lý do là bắt buộc")
    @Size(max = 255, message = "Lý do tối đa 255 ký tự")
    private String reason;
}
