package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.dto.requirement.HiringDecisionRequest;
import com.g105.prms_backend.model.dto.requirement.HiringRequestDto;
import com.g105.prms_backend.model.dto.requirement.HrStatusUpdateRequest;
import com.g105.prms_backend.service.ResourceRequirementService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/hiring-requirements")
@RequiredArgsConstructor
public class HiringRequirementController {

    private final ResourceRequirementService svc;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR','HR')")
    public List<HiringRequestDto> list(org.springframework.security.core.Authentication auth,
                                       @org.springframework.web.bind.annotation.RequestParam(required = false) String status) {
        boolean rmScope = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_RESOURCE_MANAGER"));
        return svc.listFor(rmScope, status);
    }

    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<HiringRequestDto> create(@Valid @RequestBody CreateResourceRequirementRequest req) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(svc.toDto(svc.createRequirement(req)));
    }

    /** RM sửa yêu cầu của mình khi Director chưa quyết (PENDING). */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<HiringRequestDto> update(@PathVariable Long id,
                                                  @Valid @RequestBody CreateResourceRequirementRequest req) {
        return ResponseEntity.ok(svc.toDto(svc.updateRequirement(id, req)));
    }

    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasRole('DIRECTOR')")
    public ResponseEntity<HiringRequestDto> decide(@PathVariable Long id,
                                                     @Valid @RequestBody HiringDecisionRequest req) {
        return ResponseEntity.ok(svc.decide(id, req));
    }

    // (HR, chỉ khi status = APPROVED/INPROGRESS)
    @PatchMapping("/{id}/hr-status")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<HiringRequestDto> updateHrStatus(@PathVariable Long id,
                                                             @Valid @RequestBody HrStatusUpdateRequest req) {
        return ResponseEntity.ok(svc.updateHrStatus(id, req));
    }

    /** No-op kept for FE compatibility — creation already sets PENDING directly. */
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> submit(@PathVariable Long id) {
        svc.submitRequirement(id);
        return ResponseEntity.ok().build();
    }

    /** RM thu hồi yêu cầu tuyển dụng của mình khi còn PENDING. */
    @PostMapping("/{id}/recall")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> recall(@PathVariable Long id) {
        svc.recallRequirement(id);
        return ResponseEntity.ok().build();
    }
}
