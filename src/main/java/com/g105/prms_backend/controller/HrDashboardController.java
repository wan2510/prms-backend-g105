package com.g105.prms_backend.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.hr.HrDashboardDto;
import com.g105.prms_backend.service.HrDashboardService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/hr/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HR')")
public class HrDashboardController {

    private final HrDashboardService svc;

    @GetMapping
    public HrDashboardDto dashboard() {
        return svc.getDashboard();
    }
}
