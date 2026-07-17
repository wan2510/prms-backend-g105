package com.g105.prms_backend.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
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

import com.g105.prms_backend.model.dto.leave.CreateLeaveRequestRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionRequest;
import com.g105.prms_backend.model.dto.leave.LeaveDecisionResponse;
import com.g105.prms_backend.model.dto.leave.LeaveRequestDto;
import com.g105.prms_backend.service.LeaveRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/leave-requests")
@RequiredArgsConstructor
public class LeaveRequestController {

    private final LeaveRequestService svc;

    /**  Staff see only their own; RM sees all. */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','STAFF')")
    public List<LeaveRequestDto> list(Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        boolean rm = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_RESOURCE_MANAGER"));
        return rm ? svc.listAll(status, from, to) : svc.listMine(status, from, to);
    }

    /** Staff only. */
    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LeaveRequestDto> create(@Valid @RequestBody CreateLeaveRequestRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    /** Staff cancels an own PENDING request. */
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public LeaveRequestDto cancel(@PathVariable Long id) {
        return svc.cancel(id);
    }

    /** RM only: approve or reject a PENDING request. */
    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public LeaveDecisionResponse decide(@PathVariable Long id,
                                        @Valid @RequestBody LeaveDecisionRequest req) {
        return svc.decide(id, req);
    }
}
