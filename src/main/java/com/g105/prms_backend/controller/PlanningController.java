package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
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

import com.g105.prms_backend.model.dto.planning.CreateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.CreateScopeItemRequest;
import com.g105.prms_backend.model.dto.planning.MilestoneDto;
import com.g105.prms_backend.model.dto.planning.ScopeItemDto;
import com.g105.prms_backend.model.dto.planning.UpdateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.UpdateScopeItemRequest;
import com.g105.prms_backend.service.PlanningService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * SCR-29 (UC-21/UC-22, FT-23) — Planning List: ProjectMilestone + Scope của Project.
 * GET mở cho PM + DIRECTOR (Director read-only, service phân nhánh);
 * POST/PUT chỉ PM (sở hữu dự án). BR-02: không có endpoint xoá milestone
 * (đặt status=CANCELLED qua PUT).
 */
@RestController
@RequestMapping("/api/pm/planning")
@RequiredArgsConstructor
public class PlanningController {

    private final PlanningService svc;

    // ── ProjectMilestone ───────────────────────────────────────────────────────

    @GetMapping("/milestones")
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','DIRECTOR')")
    public List<MilestoneDto> listMilestones(@RequestParam Long projectId) {
        return svc.listMilestones(projectId);
    }

    @PostMapping("/milestones")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public ResponseEntity<MilestoneDto> createMilestone(@Valid @RequestBody CreateMilestoneRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.createMilestone(req));
    }

    @PutMapping("/milestones/{id}")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public MilestoneDto updateMilestone(@PathVariable Long id,
                                        @Valid @RequestBody UpdateMilestoneRequest req) {
        return svc.updateMilestone(id, req);
    }

    // ── Scope ───────────────────────────────────────────────────────────

    @GetMapping("/scope-items")
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','DIRECTOR')")
    public List<ScopeItemDto> listScopeItems(@RequestParam Long projectId) {
        return svc.listScopeItems(projectId);
    }

    @PostMapping("/scope-items")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public ResponseEntity<ScopeItemDto> createScopeItem(@Valid @RequestBody CreateScopeItemRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.createScopeItem(req));
    }

    @PutMapping("/scope-items/{id}")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public ScopeItemDto updateScopeItem(@PathVariable Long id,
                                        @Valid @RequestBody UpdateScopeItemRequest req) {
        return svc.updateScopeItem(id, req);
    }
}
