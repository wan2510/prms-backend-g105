package com.g105.prms_backend.model.dto.allocation;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationTimelineDto {
    private Integer staffId;
    private String staffName;
    private int totalUtilization;
    private List<AssignmentBar> assignments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentBar {
        private Long assignmentId;
        private Long projectId;
        private String projectName;
        private int allocationPercent;
        private String startDate;
        private String endDate;
    }
}