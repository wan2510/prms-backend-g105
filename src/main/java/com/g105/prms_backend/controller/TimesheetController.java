package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.timesheet.CreateTimesheetRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDecisionRequest;
import com.g105.prms_backend.model.dto.timesheet.TimesheetDto;
import com.g105.prms_backend.model.dto.timesheet.TimesheetProjectOptionDto;
import com.g105.prms_backend.service.TimesheetService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** BF-07 — Timesheet & Effort. */
@RestController
@RequestMapping("/api/timesheets")
@RequiredArgsConstructor
public class TimesheetController {

    private final TimesheetService svc;

    // ── Staff ───────────────────────────────────────────────────────────

    /** FT-46 — Staff xem timesheet của mình. */
    @GetMapping("/mine")
    @PreAuthorize("hasRole('STAFF')")
    public List<TimesheetDto> mine(@RequestParam(required = false) String status) {
        return svc.listMine(status);
    }

    /** Dropdown dự án Staff được phép ghi giờ. */
    @GetMapping("/my-projects")
    @PreAuthorize("hasRole('STAFF')")
    public List<TimesheetProjectOptionDto> myProjects() {
        return svc.myProjectOptions();
    }

    /** FT-32 — Staff ghi timesheet. */
    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<TimesheetDto> create(@Valid @RequestBody CreateTimesheetRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    /** Staff xoá bản ghi còn chờ duyệt. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        svc.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** BF-07 (step 14) — Staff sửa & nộp lại timesheet đã bị từ chối (REJECTED → SUBMITTED). */
    @PatchMapping("/{id}/resubmit")
    @PreAuthorize("hasRole('STAFF')")
    public TimesheetDto resubmit(@PathVariable Long id, @Valid @RequestBody CreateTimesheetRequest req) {
        return svc.resubmit(id, req);
    }

    // ── Reviewer (TL / PM) ──────────────────────────────────────────────

    /** FT-47 — TL (team) / PM (project) xem timesheet cần duyệt. */
    @GetMapping("/review")
    @PreAuthorize("hasAnyRole('TEAM_LEAD','PROJECT_MANAGER')")
    public List<TimesheetDto> review(Authentication auth,
                                     @RequestParam(required = false) String status) {
        return svc.listForReview(scopeOf(auth), status);
    }

    /** FT-33/47 — TL/PM duyệt hoặc từ chối timesheet. */
    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasAnyRole('TEAM_LEAD','PROJECT_MANAGER')")
    public TimesheetDto decide(Authentication auth, @PathVariable Long id,
                               @Valid @RequestBody TimesheetDecisionRequest req) {
        return svc.decide(id, scopeOf(auth), req);
    }

    private static String scopeOf(Authentication auth) {
        boolean pm = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_PROJECT_MANAGER"));
        return pm ? "PM" : "TL";
    }
}
