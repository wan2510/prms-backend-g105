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
import org.springframework.web.bind.annotation.PutMapping;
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

/**
 * Leave Request. Người duyệt là TEAM LEAD của nhân viên (đổi từ RM sang TL,
 * 2026-07): data model chỉ có TL mang `team_id` nên chỉ TL mới phạm vi hoá được
 * theo team. RM/Director giữ quyền XEM toàn trung tâm và có thể yêu cầu TL xem
 * xét lại một đơn đã quyết định (đưa đơn về PENDING).
 */
@RestController
@RequestMapping("/api/leave-requests")
@RequiredArgsConstructor
public class LeaveRequestController {

    private final LeaveRequestService svc;

    private static boolean has(Authentication auth, String role) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }

    /** Staff: đơn của mình · TL: đơn của team mình · RM/Director: toàn trung tâm. */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','DIRECTOR','TEAM_LEAD','STAFF')")
    public List<LeaveRequestDto> list(Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (has(auth, "RESOURCE_MANAGER") || has(auth, "DIRECTOR")) {
            return svc.listAll(status, from, to);
        }
        // TL cũng là nhân viên, nhưng ở màn này quan tâm đơn của team mình.
        if (has(auth, "TEAM_LEAD")) {
            return svc.listForTeamLead(status, from, to);
        }
        return svc.listMine(status, from, to);
    }

    /** Staff only. */
    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<LeaveRequestDto> create(@Valid @RequestBody CreateLeaveRequestRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    /** Staff sửa đơn của mình khi còn PENDING. */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public LeaveRequestDto update(@PathVariable Long id,
                                  @Valid @RequestBody CreateLeaveRequestRequest req) {
        return svc.update(id, req);
    }

    /** Staff cancels an own PENDING request. */
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public LeaveRequestDto cancel(@PathVariable Long id) {
        return svc.cancel(id);
    }

    /** TL duyệt/từ chối đơn PENDING của nhân viên trong team mình. */
    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public LeaveDecisionResponse decide(@PathVariable Long id,
                                        @Valid @RequestBody LeaveDecisionRequest req) {
        return svc.decide(id, req);
    }

    /** RM yêu cầu TL xem xét lại đơn đã quyết định → đưa về PENDING. */
    @PatchMapping("/{id}/reopen")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public LeaveRequestDto reopen(@PathVariable Long id,
                                  @RequestBody(required = false) LeaveDecisionRequest req) {
        return svc.reopen(id, req);
    }
}
