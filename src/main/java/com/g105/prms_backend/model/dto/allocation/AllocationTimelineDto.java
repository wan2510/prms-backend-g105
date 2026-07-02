package com.g105.prms_backend.model.dto.allocation;

import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationTimelineDto {
    private UUID staffId;
    private String staffName;
    private int totalUtilization;
    private List<AssignmentBar> assignments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentBar {
        private UUID assignmentId;
        private UUID projectId;
        private String projectName;
        private int allocationPercent;
        private String startDate;
        private String endDate;
    }
}