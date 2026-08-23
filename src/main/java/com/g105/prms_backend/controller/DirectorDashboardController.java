package com.g105.prms_backend.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.dashboard.DirectorDashboardDto;
import com.g105.prms_backend.service.DirectorDashboardService;

import lombok.RequiredArgsConstructor;

/** SCR-23 — Director Dashboard, 1 call duy nhất thay vì FE tự gộp 5 API. */
@RestController
@RequestMapping("/api/director/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DIRECTOR')")
public class DirectorDashboardController {

    private final DirectorDashboardService svc;

    @GetMapping
    public DirectorDashboardDto getDashboard() {
        return svc.getDashboard();
    }
}
