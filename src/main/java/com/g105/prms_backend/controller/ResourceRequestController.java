package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.resourcerequest.CreateResourceRequestRequest;
import com.g105.prms_backend.model.dto.resourcerequest.ResourceRequestDto;
import com.g105.prms_backend.service.ResourceRequestService;

import lombok.RequiredArgsConstructor;

/**
 * Resource Request — RM lập yêu cầu bổ sung headcount, gửi Director duyệt.
 * Đổi tên từ ResourceRequirementController để khớp với FE (rmService.js:
 * getResourceRequests/createResourceRequest/... — điều 20 trong prompt tái cấu trúc RM).
 */
@RestController
@RequestMapping("/api/resource-requests")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('RESOURCE_MANAGER', 'DIRECTOR')")
public class ResourceRequestController {

    private final ResourceRequestService requestService;

    @GetMapping
    public ResponseEntity<List<ResourceRequestDto>> getRequests(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(requestService.getRequests(status));
    }

    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<ResourceRequestDto> createRequest(@RequestBody CreateResourceRequestRequest req) {
        return ResponseEntity.ok(requestService.createRequest(req));
    }

    /** RM sửa phiếu của mình khi Director chưa quyết (PENDING). */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<ResourceRequestDto> updateRequest(@PathVariable Long id,
                                                            @RequestBody CreateResourceRequestRequest req) {
        return ResponseEntity.ok(requestService.updateRequest(id, req));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> submitRequest(@PathVariable Long id) {
        requestService.submitRequest(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/recall")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> recallRequest(@PathVariable Long id) {
        requestService.recallRequest(id);
        return ResponseEntity.ok().build();
    }
}
