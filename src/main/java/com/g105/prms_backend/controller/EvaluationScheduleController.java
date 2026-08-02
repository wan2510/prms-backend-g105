package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.skill.CreateEvaluationScheduleRequest;
import com.g105.prms_backend.model.dto.skill.EvaluationScheduleDto;
import com.g105.prms_backend.model.dto.skill.RespondScheduleRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.model.dto.skill.TlEvaluationRequest;
import com.g105.prms_backend.service.EvaluationScheduleService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/evaluation-schedules")
@RequiredArgsConstructor
public class EvaluationScheduleController {

    private final EvaluationScheduleService svc;

    /** TL: schedules they sent. Staff: schedules addressed to them (UC-42 step 1). */
    @GetMapping
    @PreAuthorize("hasAnyRole('TEAM_LEAD','STAFF')")
    public List<EvaluationScheduleDto> list(Authentication auth,
                                            @RequestParam(required = false) String status) {
        boolean tl = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_TEAM_LEAD"));
        return svc.list(tl ? "TL" : "SELF", status);
    }

    /** TL only. */
    @PostMapping
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public ResponseEntity<EvaluationScheduleDto> create(
            @Valid @RequestBody CreateEvaluationScheduleRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    /** Staff accepts or declines their pending schedule. */
    @PatchMapping("/{id}/respond")
    @PreAuthorize("hasRole('STAFF')")
    public EvaluationScheduleDto respond(@PathVariable Long id,
                                         @Valid @RequestBody RespondScheduleRequest req) {
        return svc.respond(id, req);
    }

    /** TL withdraws a still-pending schedule. */
    @PatchMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public EvaluationScheduleDto withdraw(@PathVariable Long id) {
        return svc.withdraw(id);
    }

    /** TL records the evaluation outcome; result goes to HR (UC-16). */
    @PostMapping("/{id}/result")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public SkillRequestDto recordResult(@PathVariable Long id,
                                        @Valid @RequestBody TlEvaluationRequest req) {
        return svc.recordResult(id, req);
    }
}
