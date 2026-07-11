package com.g105.prms_backend.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.TeamOptionDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.service.StaffManagementService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/hr/staff")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HR')")
public class StaffManagementController {

    private final StaffManagementService svc;
    private final TeamRepository teamRepo;

    @GetMapping
    public List<StaffMemberDto> list() {
        return svc.list();
    }

    @GetMapping("/teams")
    public List<TeamOptionDto> teams() {
        return teamRepo.findByDeletedFalseOrderByTeamName().stream()
                .map(t -> TeamOptionDto.builder().id(t.getTeamId()).name(t.getTeamName()).build())
                .toList();
    }

    @PostMapping
    public ResponseEntity<StaffMemberDto> create(@Valid @RequestBody CreateStaffRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    @PutMapping("/{id}")
    public StaffMemberDto update(@PathVariable UUID id, @Valid @RequestBody UpdateStaffRequest req) {
        return svc.update(id, req);
    }

    @PatchMapping("/{id}/toggle-status")
    public StaffMemberDto toggleStatus(@PathVariable UUID id) {
        return svc.toggleStatus(id);
    }
}
