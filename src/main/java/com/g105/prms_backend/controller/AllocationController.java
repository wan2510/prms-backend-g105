package com.g105.prms_backend.controller;

import java.util.List;


import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.allocation.AllocationDto;
import com.g105.prms_backend.model.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.model.dto.allocation.CreateAllocationRequest;
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.service.AllocationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('RESOURCE_MANAGER')") // Chỉ định quyền RM truy cập
public class AllocationController {

    private final AllocationService svc;

    @GetMapping("/api/allocations")
    public ResponseEntity<List<AllocationDto>> getAllocations(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(svc.getAllocations(projectId, page, search));
    }

    @GetMapping("/api/allocations/timeline")
    public ResponseEntity<List<AllocationTimelineDto>> getTimeline(
            @RequestParam String startDate,
            @RequestParam String endDate) {
        return ResponseEntity.ok(svc.getTimeline(startDate, endDate));
    }

    @PostMapping("/api/allocations")
    public ResponseEntity<Void> create(@Valid @RequestBody CreateAllocationRequest req) {
        svc.createAllocation(req);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/api/allocations/{id}")
    public ResponseEntity<Void> update(@PathVariable Long id, @Valid @RequestBody CreateAllocationRequest req) {
        svc.updateAllocation(id, req);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/api/allocations/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        svc.deleteAllocation(id);
        return ResponseEntity.noContent().build();
    }

    // Endpoint đồng bộ danh sách dự án cho ô tìm kiếm/lựa chọn form
    @GetMapping("/api/projects")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','DIRECTOR')")
    public ResponseEntity<List<ProjectLookupDto>> getProjects() {
        return ResponseEntity.ok(svc.getProjectLookup());
    }
}