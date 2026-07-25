package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-49 — Lựa chọn "TL phụ trách" khi PM tạo yêu cầu nguồn lực.
 * staffCount = số nhân viên role STAFF trong team TL đó, giúp PM biết TL nào
 * còn người để đáp ứng.
 */
@Data
@Builder
public class TeamLeadOptionDto {
    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    private int staffCount;
}
