package com.g105.prms_backend.model.dto.staffself;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-24 — Phân bổ của chính nhân sự đăng nhập.
 * Bổ sung PM phụ trách / team / mã dự án để Staff biết mình được phân bổ vào đâu,
 * do ai quản lý. Không đổi schema — tất cả đọc từ quan hệ sẵn có.
 */
@Data
@Builder
public class MyAssignmentDto {

    Long assignmentId;
    Long projectId;
    String projectCode;
    String projectName;
    String projectManagerName;   // project.ownerPm.fullName
    String teamName;             // staff.team.teamName
    BigDecimal allocationPercent;
    LocalDate startDate;
    LocalDate endDate;
    String status;  // Proposed | Confirmed | Active | Completed | Cancelled
}
