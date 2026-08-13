package com.g105.prms_backend.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.model.dto.effort.StaffAllocationCalendarDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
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

    /**
     * Dải tải theo ngày của chính người đăng nhập — dữ liệu để màn "Công việc của
     * tôi" vẽ biểu đồ tải thay vì chỉ hiện một con số đỉnh.
     *
     * <p>Mở cho mọi role đã đăng nhập vì TL/PM cũng là nhân sự và cũng có task của
     * riêng mình; dữ liệu tự giới hạn về người đăng nhập nên không lộ tải của ai khác.
     */
    @GetMapping("/my-effort-timeline")
    @PreAuthorize("isAuthenticated()")
    public StaffEffortTimelineDto myEffortTimeline(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.getMyEffortTimeline(from, to);
    }

    /**
     * ALLOCATION EFFORT theo NGÀY của chính người đăng nhập — cho màn "Công việc của
     * tôi" hiển thị dạng LỊCH (T2–T6 xanh/đỏ), CHỈ XEM. Mở cho mọi role đã đăng nhập.
     */
    @GetMapping("/my-allocation-calendar")
    @PreAuthorize("isAuthenticated()")
    public StaffAllocationCalendarDto myAllocationCalendar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.getMyAllocationCalendar(from, to);
    }

    /** SCR-38 — Staff dashboard (số liệu thật) — chỉ Staff. */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('STAFF')")
    public StaffDashboardDto dashboard() {
        return svc.getDashboard();
    }
}
