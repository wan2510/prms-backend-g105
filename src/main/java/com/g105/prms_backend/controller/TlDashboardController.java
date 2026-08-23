package com.g105.prms_backend.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.dashboard.TlDashboardDto;
import com.g105.prms_backend.service.TlDashboardService;

import lombok.RequiredArgsConstructor;

/** SCR-23 — Department Lead dashboard. */
@RestController
@RequestMapping("/api/tl/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('TEAM_LEAD')")
public class TlDashboardController {

    private final TlDashboardService svc;

    @GetMapping
    public TlDashboardDto getDashboard() {
        return svc.getDashboard();
    }
}
