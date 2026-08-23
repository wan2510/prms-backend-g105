package com.g105.prms_backend.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.g105.prms_backend.model.dto.common.PagedResponse;
import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffImportResultDto;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.StaffOptionDto;
import com.g105.prms_backend.model.dto.hr.TeamOptionDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.service.StaffImportExportService;
import com.g105.prms_backend.service.StaffManagementService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * UC-01 (Manage Staffs Profile, HR), UC-06 (View Staff List — SCR-06 also
 * grants RM/TL read access), UC-13 (Export new-staff accounts, HR),
 * UC-14 (Import staff, HR).
 */
@RestController
@RequestMapping("/api/hr/staff")
@RequiredArgsConstructor
public class StaffManagementController {

    private final StaffManagementService svc;
    private final StaffImportExportService importExport;
    private final TeamRepository teamRepo;

    // ── UC-06: directory ────────────────────────────────────────────────

    /** Legacy unpaged list (existing FE); SCR-06: HR + read-only RM/TL. */
    @GetMapping
    @PreAuthorize("hasAnyRole('HR','RESOURCE_MANAGER','TEAM_LEAD')")
    public List<StaffMemberDto> list() {
        return svc.list();
    }

    /**
     * SCR-30 — danh sách rút gọn (id + tên, chỉ staff ACTIVE) cho PM chọn
     * người gán task. Thay cho việc mở list() đầy đủ cho PM (StaffMemberDto
     * chứa email/phone/hợp đồng... không cần thiết cho mục đích này).
     */
    @GetMapping("/options")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<StaffOptionDto> options() {
        return svc.options();
    }

    /** UC-06: filtered, sorted (by name), paginated directory. */
    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('HR','RESOURCE_MANAGER','TEAM_LEAD')")
    public PagedResponse<StaffMemberDto> search(
            @RequestParam(required = false) Integer jobLevelId,
            @RequestParam(required = false) Integer jobPositionId,
            @RequestParam(required = false) Integer skillsetId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return svc.search(jobLevelId, jobPositionId, skillsetId, status, search, page, size);
    }

    @GetMapping("/teams")
    @PreAuthorize("hasAnyRole('HR','RESOURCE_MANAGER','TEAM_LEAD')")
    public List<TeamOptionDto> teams() {
        return teamRepo.findByDeletedFalseOrderByTeamName().stream()
                .map(t -> TeamOptionDto.builder().id(t.getTeamId()).name(t.getTeamName()).build())
                .toList();
    }

    /** SCR-07 — staff profile detail (HR only). */
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('HR')")
    public StaffMemberDto detail(@PathVariable Integer id) {
        return svc.detail(id);
    }

    // ── UC-01: create / update / deactivate ─────────────────────────────

    @PostMapping
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<StaffMemberDto> create(@Valid @RequestBody CreateStaffRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('HR')")
    public StaffMemberDto update(@PathVariable Integer id,
                                 @Valid @RequestBody UpdateStaffRequest req) {
        return svc.update(id, req);
    }

    @PatchMapping("/{id}/toggle-status")
    @PreAuthorize("hasRole('HR')")
    public StaffMemberDto toggleStatus(@PathVariable Integer id) {
        return svc.toggleStatus(id);
    }

    // ── UC-13: export new-staff accounts ────────────────────────────────

    @GetMapping("/export")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<byte[]> exportNewStaff(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "xlsx") String format) {
        byte[] file = importExport.exportNewStaffAccounts(from, to, format);
        boolean xlsx = "xlsx".equalsIgnoreCase(format);
        String filename = "new-staff-accounts_" + from + "_" + to + (xlsx ? ".xlsx" : ".csv");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(xlsx
                        ? MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                        : MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(file);
    }

    // ── UC-14: import staff ─────────────────────────────────────────────

    /** UC-14 step 1 — downloadable import template. */
    @GetMapping("/import/template")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<byte[]> importTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"staff-import-template.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(importExport.importTemplate());
    }

    /**
     * UC-14 — dryRun=true returns the validation preview (step 4);
     * dryRun=false performs the confirmed import (steps 5–7).
     */
    @PostMapping("/import")
    @PreAuthorize("hasRole('HR')")
    public StaffImportResultDto importStaff(@RequestParam("file") MultipartFile file,
                                            @RequestParam(defaultValue = "false") boolean dryRun) {
        return importExport.importStaff(file, dryRun);
    }
}
