package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.service.ResourceInventoryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/resources") // Khớp hoàn toàn với rmService của React
@RequiredArgsConstructor
@PreAuthorize("hasRole('RESOURCE_MANAGER')") // Chỉ cho phép RM truy cập
public class ResourceInventoryController {

    private final ResourceInventoryService svc;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public ResponseEntity<PaginatedResourceResponse> getResources(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String position,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size) {
        return ResponseEntity.ok(svc.getResources(search, status, skill, department, position, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public ResponseEntity<ResourceDetailDto> getResourceById(@PathVariable Integer id) {
        return ResponseEntity.ok(svc.getResourceDetail(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> updateResource(@PathVariable Integer id, @Valid @RequestBody UpdateResourceRequest req) {
        svc.updateResource(id, req);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/skills")
    public ResponseEntity<List<String>> getSkills() {
        return ResponseEntity.ok(svc.getSkills());
    }

    @GetMapping("/departments")
    public ResponseEntity<List<String>> getDepartments() {
        return ResponseEntity.ok(svc.getDepartments());
    }
}