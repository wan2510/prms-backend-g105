package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.allocationrequest.AllocationRequestDto;
import com.g105.prms_backend.model.dto.allocationrequest.ConfirmAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.CreateAllocationRequestReq;
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.service.AllocationRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * SCR-47/48/49 — Allocation Request.
 *   PM: tạo yêu cầu nguồn lực (SCR-49), xem danh sách của mình (SCR-47), duyệt/từ chối ứng viên, huỷ.
 *   TL: xem yêu cầu đang mở, đề xuất ứng viên + confirm (SCR-48) hoặc raise conflict.
 */
@RestController
@RequiredArgsConstructor
public class AllocationRequestController {

    private final AllocationRequestService svc;

    // ── PM ──
    @PostMapping("/api/pm/allocation-requests")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto create(@Valid @RequestBody CreateAllocationRequestReq req) {
        return svc.create(req);
    }

    @GetMapping("/api/pm/allocation-requests")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<AllocationRequestDto> listMine() {
        return svc.listMine();
    }

    @PostMapping("/api/pm/allocation-requests/{id}/cancel")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto cancel(@PathVariable Long id) {
        return svc.cancel(id);
    }

    /** PM duyệt ứng viên TL đã gửi (REVIEWED → ALLOCATED). */
    @PostMapping("/api/pm/allocation-requests/{id}/approve")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto approve(@PathVariable Long id) {
        return svc.approve(id);
    }

    /** PM từ chối ứng viên TL đã gửi (REVIEWED → SUBMITTED, TL chọn lại). */
    @PostMapping("/api/pm/allocation-requests/{id}/reject")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto reject(@PathVariable Long id,
                                       @RequestBody(required = false) RejectAllocationReq req) {
        return svc.reject(id, req);
    }

    // ── TL ──
    @GetMapping("/api/tl/allocation-requests")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public List<AllocationRequestDto> listForTl(@RequestParam(required = false) String status) {
        return svc.listForTl(status);
    }

    @PostMapping("/api/tl/allocation-requests/{id}/confirm")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public AllocationRequestDto confirm(@PathVariable Long id, @Valid @RequestBody ConfirmAllocationReq req) {
        return svc.confirm(id, req);
    }

    @PostMapping("/api/tl/allocation-requests/{id}/raise-conflict")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public AllocationRequestDto raiseConflict(@PathVariable Long id, @RequestBody RaiseConflictReq req) {
        return svc.raiseConflict(id, req);
    }
}
