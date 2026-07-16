package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.service.ResourceRequirementService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/resource-requirements")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('RESOURCE_MANAGER', 'DIRECTOR')")
public class ResourceRequirementController {

    private final ResourceRequirementService requirementService;

    @GetMapping
    public ResponseEntity<List<HiringRequest>> getRequirements(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(requirementService.getRequirements(status));
    }

    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<HiringRequest> createRequirement(@RequestBody CreateResourceRequirementRequest req) {
        return ResponseEntity.ok(requirementService.createRequirement(req));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> submitRequirement(@PathVariable Long id) {
        requirementService.submitRequirement(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/recall")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> recallRequirement(@PathVariable Long id) {
        requirementService.recallRequirement(id);
        return ResponseEntity.ok().build();
    }
}
