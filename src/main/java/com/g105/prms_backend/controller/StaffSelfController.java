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
public class StaffSelfController {

    private final StaffSelfService svc;

    /**
     * Toàn bộ lịch sử phân công của chính mình (FT: "Công việc của tôi").
     * SCR-37 "All (authenticated)": mọi role đã đăng nhập đều xem được phân công
     * của CHÍNH MÌNH (service dùng currentUser.getStaff()).
     */
    @GetMapping("/my-assignments")
    @PreAuthorize("isAuthenticated()")
    public List<MyAssignmentDto> myAssignments() {
        return svc.getMyAssignments();
    }

    /**
     * Chỉ các phân công đang/sắp diễn ra (dùng cho workload SCR-37).
     */
    @GetMapping("/my-schedule")
    @PreAuthorize("isAuthenticated()")
    public List<MyAssignmentDto> mySchedule() {
        return svc.getMyUpcomingAssignments();
    }

    /** SCR-38 — Staff dashboard (số liệu thật) — chỉ Staff. */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('STAFF')")
    public StaffDashboardDto dashboard() {
        return svc.getDashboard();
    }
}
