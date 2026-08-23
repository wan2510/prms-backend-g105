package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.model.dto.team.TeamProjectOptionDto;
import com.g105.prms_backend.model.dto.team.TlAssignRequest;
import com.g105.prms_backend.model.dto.team.TlTeamMemberDto;
import com.g105.prms_backend.service.TlTeamService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** FT-13/33 — Department Lead: quản lý team & gán thành viên vào dự án. */
@RestController
@RequestMapping("/api/tl/team")
@RequiredArgsConstructor
@PreAuthorize("hasRole('TEAM_LEAD')")
public class TlTeamController {

    private final TlTeamService svc;

    @GetMapping("/members")
    public List<TlTeamMemberDto> members() {
        return svc.listMembers();
    }

    /** SCR-48 — ứng viên allocation: chỉ nhân sự role STAFF trong team TL. */
    @GetMapping("/staff-candidates")
    public List<TlTeamMemberDto> staffCandidates() {
        return svc.listStaffCandidates();
    }

    @GetMapping("/projects")
    public List<TeamProjectOptionDto> projects() {
        return svc.assignableProjects();
    }

    @GetMapping("/members/{staffId}/assignments")
    public List<MyAssignmentDto> memberAssignments(@PathVariable Integer staffId) {
        return svc.memberAssignments(staffId);
    }

    @PostMapping("/assignments")
    public ResponseEntity<Void> assign(@Valid @RequestBody TlAssignRequest req) {
        svc.assign(req);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @DeleteMapping("/assignments/{id}")
    public ResponseEntity<Void> remove(@PathVariable Long id) {
        svc.removeAssignment(id);
        return ResponseEntity.noContent().build();
    }
}
