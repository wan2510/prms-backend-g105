package com.g105.prms_backend.controller;
import com.g105.prms_backend.model.dto.escalation.*;
import com.g105.prms_backend.service.EscalationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
@RestController @RequestMapping("/api/escalations") @RequiredArgsConstructor
public class EscalationController {
    private final EscalationService svc;

    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<EscalationDto> create(@Valid @RequestBody CreateEscalationRequest req) {
        return ResponseEntity.ok(svc.create(req));
    }
    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public List<EscalationDto> list() { return svc.list(); }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR')")
    public EscalationDto detail(@PathVariable UUID id) { return svc.detail(id); }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasRole('DIRECTOR')")
    public ResponseEntity<EscalationDto> decision(@PathVariable UUID id,
                                                  @Valid @RequestBody DirectorDecisionRequest req) {
        return ResponseEntity.ok(svc.recordDecision(id, req));
    }
    @PostMapping("/{id}/implement")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<EscalationDto> implement(@PathVariable UUID id,
                                                   @Valid @RequestBody ImplementRequest req) {
        return ResponseEntity.ok(svc.implement(id, req));
    }
}
