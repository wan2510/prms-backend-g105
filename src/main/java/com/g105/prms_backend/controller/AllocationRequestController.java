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
import com.g105.prms_backend.model.dto.allocationrequest.MatchingTeamDto;
import com.g105.prms_backend.model.dto.allocationrequest.RaiseConflictReq;
import com.g105.prms_backend.model.dto.allocationrequest.RejectAllocationReq;
import com.g105.prms_backend.model.dto.allocationrequest.RmAllocationGroupDto;
import com.g105.prms_backend.model.dto.allocationrequest.UpdateAllocationRequestReq;
import com.g105.prms_backend.service.AllocationRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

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

    /** PM sửa lại yêu cầu của mình khi RM/TL chưa xử lý xong (PENDING/SUBMITTED). */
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

    /** PM xem tải của ứng viên TL đã gửi cho CHÍNH yêu cầu mình tạo — chỉ để tham khảo,
     *  quyết định cuối nay thuộc RM (xem /api/rm/allocation-requests/{id}/accept). */
    @GetMapping("/api/pm/allocation-requests/{id}/candidates")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<CandidateWorkloadDto> candidateWorkloadForPm(@PathVariable Long id) {
        return svc.candidateWorkloadForPm(id);
    }

    // ── RM ──

    /** Hộp thư của RM: mọi yêu cầu đang chờ RM xử lý (mặc định PENDING + REVIEWED nếu status bỏ trống). */
    @GetMapping("/api/rm/allocation-requests")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public List<AllocationRequestDto> listForRm(@RequestParam(required = false) String status) {
        return svc.listForRm(status);
    }

    /** RM duyệt yêu cầu vừa tạo, mở cho TL thấy (PENDING → SUBMITTED). */
    @PostMapping("/api/rm/allocation-requests/{id}/approve")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationRequestDto approveRequest(@PathVariable Long id) {
        return svc.approveRequest(id);
    }

    /** RM từ chối yêu cầu, kèm lý do bắt buộc (PENDING → CANCELLED). */
    @PostMapping("/api/rm/allocation-requests/{id}/reject")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationRequestDto rejectRequest(@PathVariable Long id,
                                              @RequestBody(required = false) RejectAllocationReq req) {
        return svc.rejectRequest(id, req);
    }

    /** RM xem hồ sơ + tải của ứng viên TL đã gửi — đánh giá mức độ phù hợp trước khi quyết định. */
    @GetMapping("/api/rm/allocation-requests/{id}/candidates")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public List<CandidateWorkloadDto> candidatesForRm(@PathVariable Long id) {
        return svc.candidatesForRm(id);
    }

    /** RM xem cả NHÓM yêu cầu: giỏ thẻ ứng viên + đếm số lượng tuyển theo vị trí. */
    @GetMapping("/api/rm/allocation-requests/{id}/group")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public RmAllocationGroupDto rmGroup(@PathVariable Long id) {
        return svc.rmGroupView(id);
    }

    /** RM xem phòng ban phù hợp Vị trí + tải nhân sự trong đó (đánh giá trước khi duyệt). */
    @GetMapping("/api/rm/allocation-requests/{id}/matching-team")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public MatchingTeamDto rmMatchingTeam(@PathVariable Long id) {
        return svc.rmMatchingTeam(id);
    }

    /** RM NHẬN ứng viên TL gửi (REVIEWED → ALLOCATED). Tự sinh CONFLICTED nếu vượt trần. */
    @PostMapping("/api/rm/allocation-requests/{id}/accept")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationRequestDto acceptCandidate(@PathVariable Long id) {
        return svc.acceptCandidate(id);
    }

    /** RM TỪ CHỐI ứng viên, kèm lý do bắt buộc, trả về hàng đợi TL (REVIEWED → SUBMITTED). */
    @PostMapping("/api/rm/allocation-requests/{id}/decline")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationRequestDto declineCandidate(@PathVariable Long id,
                                                 @RequestBody(required = false) RejectAllocationReq req) {
        return svc.declineCandidate(id, req);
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

    /** TL đổi lại ứng viên đã gửi, khi RM chưa quyết định (REVIEWED). */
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