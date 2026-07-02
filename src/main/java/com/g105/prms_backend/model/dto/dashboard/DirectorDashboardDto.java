package com.g105.prms_backend.model.dto.dashboard;

import java.util.List;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DirectorDashboardDto {
    private long projectsCount;
    private long resourcesCount;
    private int avgUtilization;
    private long escalationsCount;
    private List<PendingReportSummary> pendingReports;
    private List<HrRequestSummary> hrRequests;

    @Data
    @Builder
    public static class PendingReportSummary {
        private String id;
        private String projectName;
        private String reportType;
        private String senderName;
        private String createdAt;
    }

    @Data
    @Builder
    public static class HrRequestSummary {
        private String id;
        private String title;
        private int headcount;
        private String priority;
        private String neededBy;
    }
}