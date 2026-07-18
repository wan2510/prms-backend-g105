package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.service.StaffSelfService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STAFF')")
public class StaffSelfController {

    private final StaffSelfService svc;

    /**
     * Toàn bộ lịch sử phân công của chính mình (FT: "Công việc của tôi").
     */
    @GetMapping("/my-assignments")
    public List<MyAssignmentDto> myAssignments() {
        return svc.getMyAssignments();
    }

    /**
     * Chỉ các phân công đang/sắp diễn ra (dùng cho mục "Lịch phân công" trên
     * menu).
     */
    @GetMapping("/my-schedule")
    public List<MyAssignmentDto> mySchedule() {
        return svc.getMyUpcomingAssignments();
    }

    /** SCR-23 — Staff dashboard (số liệu thật). */
    @GetMapping("/dashboard")
    public StaffDashboardDto dashboard() {
        return svc.getDashboard();
    }
}
