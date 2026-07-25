package com.g105.prms_backend.model.dto.task;

import java.math.BigDecimal;

import lombok.Builder;
import lombok.Data;

/** SCR-30: ứng viên mà TL đã đề xuất và PM đã duyệt cho đúng project. */
@Data
@Builder
public class TaskAssignableStaffDto {
    private Integer staffId;
    private String fullName;
    private BigDecimal allocationPercent;
}
