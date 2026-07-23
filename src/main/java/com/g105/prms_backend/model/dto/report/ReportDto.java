package com.g105.prms_backend.model.dto.report;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportDto {
    private Long reportId;
    // Khớp field `type` mà rmService.getReports/FE Director dùng để filter
    // (report_type.code, vd: PROGRESS | RESOURCE_REQUEST | ISSUE)
    private String type;
    private String typeName;
    private String projectName;
    private String senderName;
    /** SCR-40/41 — FE cần id người gửi để chỉ hiện nút Edit trên report của chính mình. */
    private Integer senderStaffId;
    private Long projectId;
    private String summary;
    // PENDING | REVIEWED | REJECTED
    private String status;
    private String reviewedByName;
    private String reviewNote;
    private OffsetDateTime reviewedAt;
    private OffsetDateTime createdAt;
}
