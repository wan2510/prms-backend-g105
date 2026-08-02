package com.g105.prms_backend.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.dashboard.PmDashboardDto;
import com.g105.prms_backend.service.PmDashboardService;

import lombok.RequiredArgsConstructor;

/** SCR-23 — Project Manager dashboard. */
@RestController
@RequestMapping("/api/pm/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PROJECT_MANAGER')")
public class PmDashboardController {

    private final PmDashboardService svc;

    @GetMapping
    public PmDashboardDto getDashboard() {
        return svc.getDashboard();
    }
}
