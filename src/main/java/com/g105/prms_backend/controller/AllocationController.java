package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.allocation.AllocationDto;
import com.g105.prms_backend.model.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.service.AllocationService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('RESOURCE_MANAGER')") // RM chỉ được XEM (SCR-13 Staff Work List / SCR-17 Staff Profile)
public class AllocationController {

    private final AllocationService svc;

    @GetMapping("/api/allocations")
    public ResponseEntity<List<AllocationDto>> getAllocations(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(svc.getAllocations(projectId, search));
    }

    @GetMapping("/api/allocations/timeline")
    public ResponseEntity<List<AllocationTimelineDto>> getTimeline(
            @RequestParam String startDate,
            @RequestParam String endDate) {
        return ResponseEntity.ok(svc.getTimeline(startDate, endDate));
    }

    // Endpoint đồng bộ danh sách dự án cho ô tìm kiếm/lựa chọn form
    @GetMapping("/api/projects")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','DIRECTOR')")
    public ResponseEntity<List<ProjectLookupDto>> getProjects() {
        return ResponseEntity.ok(svc.getProjectLookup());
    }

    // NOTE (SCR-13/17): RM KHÔNG tự tạo/sửa/xoá allocation. Assignment chỉ sinh
    // qua luồng PM → TL (SCR-47/48 – AllocationRequest). Các endpoint mutation
    // POST/PUT/DELETE /api/allocations đã được gỡ bỏ theo đúng phân quyền FDS.
}
