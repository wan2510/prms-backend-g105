package com.g105.prms_backend.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.conflict.AllocationAnalysisDto;
import com.g105.prms_backend.model.dto.conflict.CastVoteRequest;
import com.g105.prms_backend.model.dto.conflict.CloseConflictRequest;
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.ConfirmFinalDecisionRequest;
import com.g105.prms_backend.model.dto.conflict.DashboardStatsDto;
import com.g105.prms_backend.model.dto.conflict.PendingReportDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.ResourcePoolDto;
import com.g105.prms_backend.model.dto.conflict.RespondProposalRequest;
import com.g105.prms_backend.model.dto.effort.StaffAllocationCalendarDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.service.ConflictService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/conflicts") 
@RequiredArgsConstructor
public class ConflictController {
    
    private final ConflictService svc;

    // UC-32 Allowed Roles: Teamlead, RM, PM, HR, Director (UCS §UC-32 wins over
    // the narrower SCR-20 list — HR gets read-only visibility).
    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public List<ConflictCaseDto> list(@RequestParam(required=false) String status) {
        return svc.list(status);
    }

    // SCR-27 "List Resolve Way" — cùng nhóm quyền xem với UC-32.
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public ConflictCaseDto detail(@PathVariable Long id) {
        return svc.detail(id);
    }

    /**
     * Id các phương án Director đã bỏ phiếu Tán thành trong vụ việc — để mọi role thấy
     * "Giám đốc đã chọn" ngay khi Director vote (chưa cần Ban hành phán quyết ràng buộc).
     */
    @GetMapping("/{id}/director-approved")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public List<Long> directorApproved(@PathVariable Long id) {
        return svc.directorApprovedProposalIds(id);
    }

    /**
     * Dữ liệu điền sẵn cho phiếu Hiring Request (Dự án / Vị trí / Level / Skill) khi RM
     * chốt phương án "tuyển nhân sự ngoài" — lấy từ đơn allocation request của nhân sự.
     */
    @GetMapping("/{id}/hiring-prefill")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public java.util.Map<String, Object> hiringPrefill(@PathVariable Long id) {
        return svc.hiringPrefill(id);
    }

    /**
     * Dải tải theo thời gian của nhân sự bị ảnh hưởng — dữ liệu để màn xử lý
     * xung đột vẽ các đoạn phân bổ và tô đúng khoảng bị vượt trần, thay vì chỉ
     * hiện một con số tổng không cho biết quá tải ở đoạn nào.
     *
     * <p>Cùng nhóm quyền xem với GET /{id}: PM ngoài cuộc vẫn bị chặn ở service.
     */
    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public StaffEffortTimelineDto timeline(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.timeline(id, from, to);
    }

    /** Timeline của một nhân sự bất kỳ — dùng khi TL xem trước tải của ứng viên. */
    @GetMapping("/timeline/staff/{staffId}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public StaffEffortTimelineDto staffTimeline(
            @PathVariable Integer staffId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.staffTimeline(staffId, from, to);
    }

    /**
     * ALLOCATION EFFORT theo NGÀY của nhân sự bị ảnh hưởng — dữ liệu cho màn xử lý
     * xung đột dạng LỊCH (T2–T6 xanh/đỏ). Thay biểu đồ dải tải cũ.
     */
    @GetMapping("/{id}/allocation-calendar")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public StaffAllocationCalendarDto allocationCalendar(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.allocationCalendar(id, from, to);
    }

    /** Lịch phân bổ của một nhân sự bất kỳ — dùng chung component lịch. */
    @GetMapping("/calendar/staff/{staffId}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public StaffAllocationCalendarDto staffAllocationCalendar(
            @PathVariable Integer staffId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return svc.staffAllocationCalendar(staffId, from, to);
    }

    // BF-05 (step 3): TL/PM/RM đều được khởi động phân tích (mở cổng đề xuất phương án).
    @PostMapping("/{id}/analyse")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD')")
    public ResponseEntity<Void> analyse(@PathVariable Long id) {
        svc.analyse(id); 
        return ResponseEntity.ok().build();
    }

    @GetMapping("/analysis/staff/{staffId}")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public AllocationAnalysisDto analysis(@PathVariable Integer staffId) {
        return svc.analysis(staffId);
    }

    // SCR-36 Propose mode: TL/RM/PM/Director đề xuất phương án (case phải InReview).
    @PostMapping("/{id}/proposals")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','DIRECTOR')")
    public ResponseEntity<Void> propose(@PathVariable Long id,
                                        @Valid @RequestBody ProposeResolutionRequest req) {
        svc.propose(id, req);
        return ResponseEntity.ok().build();
    }

    // SCR-36 Vote mode: TL/RM/PM/Director bầu Approve/Reject trên một phương án.
    @PostMapping("/proposals/{proposalId}/vote")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','DIRECTOR')")
    public ResponseEntity<Void> vote(@PathVariable Long proposalId,
                                     @Valid @RequestBody CastVoteRequest req) {
        svc.castVote(proposalId, req);
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/{caseId}/proposals/{proposalId}/respond")
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','TEAM_LEAD')")
    public ResponseEntity<Void> respond(@PathVariable Long caseId, @PathVariable Long proposalId,
                                        @Valid @RequestBody RespondProposalRequest req) {
        svc.respond(caseId, proposalId, req); 
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> close(@PathVariable Long id,
                                      @Valid @RequestBody CloseConflictRequest req) {
        svc.close(id, req);
        return ResponseEntity.ok().build();
    }

    // CASE A — RM chốt Final Decision (Resolution Type đã thống nhất) cho luồng thường.
    // Sau khi chốt, chỉ hành động khớp loại này được thực thi (khoá ở BE lẫn FE).
    @PostMapping("/{id}/final-decision")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ConflictCaseDto confirmFinalDecision(@PathVariable Long id,
                                                @Valid @RequestBody ConfirmFinalDecisionRequest req) {
        return svc.confirmFinalDecision(id, req);
    }

    // (Đã bỏ endpoint POST /raise-flag: Staff không còn tự báo cáo xung đột —
    //  hệ thống tự phát hiện over-allocation qua checkAndCreateConflictCase.)

    // ── 4 ENDPOINTS CHO DASHBOARD CỦA RM ĐỂ FIX LỖI 404 / NO RESOURCE FOUND ──

    @GetMapping("/dashboard/stats")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public DashboardStatsDto getDashboardStats() {
        return svc.getDashboardStats();
    }

    @GetMapping("/dashboard/resource-pool")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public List<ResourcePoolDto> getDashboardResourcePool() {
        return svc.getDashboardResourcePool();
    }

    @GetMapping("/dashboard/recent-conflicts")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public List<ConflictCaseDto> getDashboardRecentConflicts() {
        return svc.getDashboardRecentConflicts();
    }

    @GetMapping("/dashboard/pending-reports")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public List<PendingReportDto> getDashboardPendingReports() {
        return svc.getDashboardPendingReports();
    }
}