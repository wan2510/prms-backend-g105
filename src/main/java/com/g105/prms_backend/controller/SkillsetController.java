package com.g105.prms_backend.controller;

import java.util.List;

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

import com.g105.prms_backend.model.dto.admin.DictionaryItemDto;
import com.g105.prms_backend.model.dto.admin.DictionaryRequest;
import com.g105.prms_backend.service.DictionaryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;


@RestController
@RequestMapping("/api/dictionaries/skillsets")
@RequiredArgsConstructor
public class SkillsetController {

    private final DictionaryService svc;

    @GetMapping
    @PreAuthorize("""
        hasAnyRole(
            'ADMIN',
            'HR',
            'RESOURCE_MANAGER',
            'PROJECT_MANAGER',
            'TEAM_LEAD',
            'STAFF'
            
        )
    """)
    public List<DictionaryItemDto> getAll() {
        return svc.getSkillsets();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DictionaryItemDto> create(
            @Valid @RequestBody DictionaryRequest req) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(svc.createSkillset(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public DictionaryItemDto update(
            @PathVariable Integer id,
            @Valid @RequestBody DictionaryRequest req) {

        return svc.updateSkillset(id, req);
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> toggle(
            @PathVariable Integer id) {

        svc.toggleSkillset(id);
        return ResponseEntity.ok().build();
    }
}