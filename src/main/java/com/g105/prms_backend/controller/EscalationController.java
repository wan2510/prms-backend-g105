package com.g105.prms_backend.controller;

import com.g105.prms_backend.model.dto.escalation.*;
import com.g105.prms_backend.service.EscalationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/escalations") @RequiredArgsConstructor
public class EscalationController {
    private final EscalationService svc;

    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<EscalationDto> create(@Valid @RequestBody CreateEscalationRequest req) {
        return ResponseEntity.ok(svc.escalate(req));
    }

    /** RM sửa phân tích / phương án đề xuất khi Director chưa quyết. */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<EscalationDto> update(@PathVariable Long id,
                                                @Valid @RequestBody CreateEscalationRequest req) {
        return ResponseEntity.ok(svc.update(id, req));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public List<EscalationDto> list(@RequestParam(required = false) String status) { return svc.list(status); }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public EscalationDto detail(@PathVariable Long id) { return svc.detail(id); }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasRole('DIRECTOR')")
    public ResponseEntity<EscalationDto> decision(@PathVariable Long id,
                                                  @Valid @RequestBody DirectorDecisionRequest req) {
        return ResponseEntity.ok(svc.recordDirectorDecision(id, req));
    }

    @PostMapping("/{id}/implement")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<EscalationDto> implement(@PathVariable Long id,
                                                   @Valid @RequestBody ImplementRequest req) {
        return ResponseEntity.ok(svc.implementDecision(id, req));
    }
}
