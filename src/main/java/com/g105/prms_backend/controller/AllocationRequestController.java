package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.allocationrequest.AllocationRequestDto;
import com.g105.prms_backend.model.dto.allocationrequest.CandidateWorkloadDto;
import com.g105.prms_backend.model.dto.allocationrequest.ConfirmAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.CreateAllocationRequestReq;
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.TeamLeadOptionDto;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.service.AllocationRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * SCR-47/48/49 — Allocation Request.
 *   PM: tạo yêu cầu nguồn lực (SCR-49, có thể nhiều vị trí + chỉ định TL phụ trách),
 *       xem danh sách của mình (SCR-47), huỷ, duyệt / từ chối ứng viên TL gửi.
 *   TL: xem yêu cầu được giao, xem tải nhân sự, gửi ứng viên (SCR-48) hoặc báo xung đột.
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

    /** Danh sách TL để PM chọn "TL phụ trách" trong form tạo yêu cầu. */
    @GetMapping("/api/pm/allocation-requests/team-leads")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<TeamLeadOptionDto> teamLeadOptions() {
        return svc.teamLeadOptions();
    }

    /** PM sửa lại yêu cầu của mình khi TL chưa gửi ứng viên (SUBMITTED/PENDING). */
    @PutMapping("/api/pm/allocation-requests/{id}")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto update(@PathVariable Long id,
                                       @Valid @RequestBody UpdateAllocationRequestReq req) {
        return svc.update(id, req);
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

    /** PM từ chối ứng viên, trả yêu cầu về hàng đợi cho TL (REVIEWED → SUBMITTED). */
    @PostMapping("/api/pm/allocation-requests/{id}/reject")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public AllocationRequestDto reject(@PathVariable Long id,
                                       @RequestBody(required = false) RejectAllocationReq req) {
        return svc.reject(id, req);
    }

    /** Tải công việc của ứng viên TL đã gửi — PM xem trước khi duyệt. */
    @GetMapping("/api/pm/allocation-requests/{id}/candidates")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<CandidateWorkloadDto> candidateWorkloadForPm(@PathVariable Long id) {
        return svc.candidateWorkloadForPm(id);
    }

    // ── TL ──
    @GetMapping("/api/tl/allocation-requests")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public List<AllocationRequestDto> listForTl(@RequestParam(required = false) String status) {
        return svc.listForTl(status);
    }

    /** Ứng viên trong team kèm % đã bận / còn trống trong đúng khoảng thời gian yêu cầu. */
    @GetMapping("/api/tl/allocation-requests/{id}/candidates")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public List<CandidateWorkloadDto> candidatesForTl(@PathVariable Long id) {
        return svc.candidatesForTl(id);
    }

    @PostMapping("/api/tl/allocation-requests/{id}/confirm")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public AllocationRequestDto confirm(@PathVariable Long id, @Valid @RequestBody ConfirmAllocationReq req) {
        return svc.confirm(id, req);
    }

    /** TL đổi lại ứng viên đã gửi, khi PM chưa duyệt (REVIEWED). */
    @PutMapping("/api/tl/allocation-requests/{id}/candidate")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public AllocationRequestDto changeCandidate(@PathVariable Long id,
                                                @Valid @RequestBody ConfirmAllocationReq req) {
        return svc.changeCandidate(id, req);
    }

    @PostMapping("/api/tl/allocation-requests/{id}/raise-conflict")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public AllocationRequestDto raiseConflict(@PathVariable Long id, @RequestBody RaiseConflictReq req) {
        return svc.raiseConflict(id, req);
    }
}
