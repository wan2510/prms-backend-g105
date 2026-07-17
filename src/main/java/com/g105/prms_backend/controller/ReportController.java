package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.service.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * BF-07/BF-09 — Periodic Resource Reporting. Khớp path/param mà FE
 * (rmService.js getReports/approveReport/rejectReport, Director's
 * DirectorReportsPage) đang gọi: GET /api/reports?status&type&projectId,
 * PATCH /api/reports/{id}/review { action, reviewNote }.
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService svc;

    // Xem: TL/PM (chủ báo cáo), RM (người duyệt), HR + Director (SCR-24, chỉ xem)
    @GetMapping
    @PreAuthorize("hasAnyRole('TEAM_LEAD','PROJECT_MANAGER','RESOURCE_MANAGER','HR','DIRECTOR')")
    public List<ReportDto> list(@RequestParam(required = false) String status,
                                 @RequestParam(required = false) String type,
                                 @RequestParam(required = false) Long projectId) {
        return svc.list(status, type, projectId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEAM_LEAD','PROJECT_MANAGER','RESOURCE_MANAGER','HR','DIRECTOR')")
    public ReportDto detail(@PathVariable Long id) {
        return svc.detail(id);
    }

    // UC-41 Allowed Roles: Teamlead, RM, PM, HR (was TL/PM only)
    @PostMapping
    @PreAuthorize("hasAnyRole('TEAM_LEAD','PROJECT_MANAGER','RESOURCE_MANAGER','HR')")
    public ResponseEntity<ReportDto> create(@Valid @RequestBody CreateReportRequest req) {
        return ResponseEntity.ok(svc.create(req));
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<ReportDto> review(@PathVariable Long id, @Valid @RequestBody ReviewReportRequest req) {
        return ResponseEntity.ok(svc.review(id, req));
    }
}
