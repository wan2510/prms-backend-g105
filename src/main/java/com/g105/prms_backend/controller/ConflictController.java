package com.g105.prms_backend.controller;
import com.g105.prms_backend.dto.conflict.*;
import com.g105.prms_backend.service.ConflictService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
@RestController @RequestMapping("/api/conflicts") @RequiredArgsConstructor
public class ConflictController {
    private final ConflictService svc;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD')")
    public List<ConflictCaseDto> list(@RequestParam(required=false) String status) {
        return svc.list(status);
    }
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD')")
    public ConflictCaseDto detail(@PathVariable UUID id) { return svc.detail(id); }

    @PostMapping("/{id}/analyse")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> analyse(@PathVariable UUID id) {
        svc.analyse(id); return ResponseEntity.ok().build();
    }
    @GetMapping("/analysis/staff/{staffId}")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationAnalysisDto analysis(@PathVariable UUID staffId) {
        return svc.analysis(staffId);
    }
    @PostMapping("/{id}/proposals")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> propose(@PathVariable UUID id,
                                        @Valid @RequestBody ProposeResolutionRequest req) {
        svc.propose(id, req); return ResponseEntity.ok().build();
    }
    @PatchMapping("/{caseId}/proposals/{proposalId}/respond")
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','TEAM_LEAD')")
    public ResponseEntity<Void> respond(@PathVariable UUID caseId, @PathVariable UUID proposalId,
                                        @Valid @RequestBody RespondProposalRequest req) {
        svc.respond(caseId, proposalId, req); return ResponseEntity.ok().build();
    }
    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> close(@PathVariable UUID id,
                                      @Valid @RequestBody CloseConflictRequest req) {
        svc.close(id, req); return ResponseEntity.ok().build();
    }
}
