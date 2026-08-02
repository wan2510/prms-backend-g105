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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.skill.CreateSkillRequestRequest;
import com.g105.prms_backend.model.dto.skill.HrSkillDecisionRequest;
import com.g105.prms_backend.model.dto.skill.SkillRequestDto;
import com.g105.prms_backend.service.SkillRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/skill-requests")
@RequiredArgsConstructor
public class SkillRequestController {

    private final SkillRequestService svc;

    private static String scopeOf(Authentication auth) {
        boolean hr = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_HR"));
        if (hr) {
            return "HR";
        }
        boolean tl = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_TEAM_LEAD"));
        return tl ? "TL" : "SELF";
    }

    /** HR sees all, TL sees own team, Staff sees own requests. */
    @GetMapping
    @PreAuthorize("hasAnyRole('HR','TEAM_LEAD','STAFF')")
    public List<SkillRequestDto> list(Authentication auth,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) Integer staffId) {
        return svc.list(scopeOf(auth), status, staffId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('HR','TEAM_LEAD','STAFF')")
    public SkillRequestDto detail(@PathVariable Long id) {
        return svc.detail(id);
    }

    /** Staff only. */
    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<SkillRequestDto> create(@Valid @RequestBody CreateSkillRequestRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    /** Staff sửa yêu cầu của chính mình khi còn PENDING (dùng lại body của create). */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public SkillRequestDto update(@PathVariable Long id,
                                  @Valid @RequestBody CreateSkillRequestRequest req) {
        return svc.update(id, req);
    }

    /** Staff huỷ yêu cầu của chính mình khi còn PENDING. */
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public SkillRequestDto cancel(@PathVariable Long id) {
        return svc.cancel(id);
    }

    /** HR only: approve-and-apply or reject. */
    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasRole('HR')")
    public SkillRequestDto decide(@PathVariable Long id,
                                  @Valid @RequestBody HrSkillDecisionRequest req) {
        return svc.decide(id, req);
    }
}
