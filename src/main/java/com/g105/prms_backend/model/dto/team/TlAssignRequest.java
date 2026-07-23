package com.g105.prms_backend.model.dto.team;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** TL gán một thành viên team vào dự án (tạo Assignment). */
@Data
public class TlAssignRequest {

    @NotNull(message = "staffId là bắt buộc")
    private Integer staffId;

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotNull(message = "Tỉ lệ phân bổ là bắt buộc")
    @Min(value = 1, message = "Tỉ lệ phân bổ phải > 0")
    @Max(value = 100, message = "Tỉ lệ phân bổ không vượt quá 100")
    private Integer allocationPercent;

    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "Ngày kết thúc là bắt buộc")
    private LocalDate endDate;

    /** Nếu true và dự án có liên kết Azure -> tạo work item ghi nhận phân công. */
    private boolean syncToAzure;
}
