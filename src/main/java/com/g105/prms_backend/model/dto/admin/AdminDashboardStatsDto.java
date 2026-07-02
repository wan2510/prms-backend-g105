package com.g105.prms_backend.model.dto.admin;
import lombok.*;

@Data @Builder
public class AdminDashboardStatsDto {
    long totalUsers;
    long totalProjectTypes;
    long totalReportTypes;
    long todayLogsCount;
}
