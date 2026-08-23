package com.g105.prms_backend.model.dto.project;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Builder;
import lombok.Data;

/**
 * Một dòng "nhân sự đang tham gia dự án của PM": mỗi phân bổ chính thức
 * (CONFIRMED/ACTIVE, sinh từ yêu cầu nguồn lực đã duyệt) của một nhân sự vào một
 * dự án mà PM sở hữu. Dùng cho màn "Nhân sự dự án" của PM (chỉ xem).
 *
 * <p>Một nhân sự có thể xuất hiện nhiều dòng nếu tham gia nhiều dự án hoặc có
 * nhiều đợt phân bổ — mỗi dòng kèm % công suất và khoảng thời gian riêng.
 */
@Data
@Builder
public class ProjectStaffDto {

    private Long projectId;
    private String projectName;

    private Integer staffId;
    private String fullName;
    private String employeeCode;
    private String jobPositionName;
    private String jobLevelName;

    /** % công suất nhân sự dành cho dự án này trong đợt phân bổ. */
    private BigDecimal allocationPercent;
    private LocalDate startDate;
    private LocalDate endDate;
    /** Trạng thái phân bổ (Confirmed/Active…). */
    private String status;
}
