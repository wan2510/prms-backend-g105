package com.g105.prms_backend.model.dto.dashboard;

import java.util.List;

import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;

import lombok.Builder;
import lombok.Data;

/** BF-09 — số liệu tổng hợp cho Director Dashboard (SCR-23). */
@Data
@Builder
public class DirectorDashboardDto {
    private long projectsCount;
    private long resourcesCount;
    private int avgUtilization;
    private long escalationsCount;
    private List<ReportDto> recentReports;
    private List<HiringRequestDto> pendingHiringRequests;
}
