package com.g105.prms_backend.model.dto.timesheet;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Dropdown dự án Staff được phép ghi timesheet (lấy từ assignment của họ). */
@Data
@AllArgsConstructor
public class TimesheetProjectOptionDto {
    private Long projectId;
    private String projectName;
}
