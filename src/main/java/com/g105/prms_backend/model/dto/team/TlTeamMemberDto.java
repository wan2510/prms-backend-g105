package com.g105.prms_backend.model.dto.team;

import java.util.List;

import lombok.Builder;
import lombok.Data;

/** Thành viên trong team của TL, kèm tình trạng phân bổ hiện tại. */
@Data
@Builder
public class TlTeamMemberDto {
    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    private String jobLevelName;
    private String status;
    private int totalAllocationPercent;
    private int activeProjectCount;
    private List<String> projectNames;
}
