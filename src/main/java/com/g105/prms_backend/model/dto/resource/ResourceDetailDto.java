package com.g105.prms_backend.model.dto.resource;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceDetailDto {
    private Integer id;
    private String name;
    private String email;
    private String department;
    private String position;
    private String level;
    private int allocationPercent;
    private String status;
    private List<String> skills;
    private String note;
    private List<CurrentAssignmentSummary> currentAssignments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CurrentAssignmentSummary {
        private Long assignmentId;
        private String projectName;
        private String startDate;
        private String endDate;
        private int allocationPercent;
        private String role;
    }
}