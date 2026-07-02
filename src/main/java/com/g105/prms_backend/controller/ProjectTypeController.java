package com.g105.prms_backend.controller;

import com.g105.prms_backend.model.dto.admin.*;
import com.g105.prms_backend.service.DictionaryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/project-types")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ProjectTypeController {
    private final DictionaryService svc;

    @GetMapping
    public List<DictionaryItemDto> getAll() { return svc.getProjectTypes(); }

    @PostMapping
    public ResponseEntity<DictionaryItemDto> create(@Valid @RequestBody DictionaryRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.createProjectType(req));
    }

    @PutMapping("/{id}")
    public DictionaryItemDto update(@PathVariable UUID id, @Valid @RequestBody DictionaryRequest req) {
        return svc.updateProjectType(id, req);
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<Void> toggle(@PathVariable UUID id) {
        svc.toggleProjectType(id); return ResponseEntity.ok().build();
    }
}
