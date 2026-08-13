package com.g105.prms_backend.controller;

import com.g105.prms_backend.model.dto.admin.*;
import com.g105.prms_backend.service.DictionaryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;


@RestController
@RequestMapping("/api/admin/project-types")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ProjectTypeController {
    private final DictionaryService svc;

    // BF-03: PM (và Director) cần đọc danh mục loại dự án để chọn khi tạo/sửa dự án.
    // Override quyền GET rộng hơn class-level ADMIN; create/update/toggle vẫn ADMIN.
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','PROJECT_MANAGER','DIRECTOR','RESOURCE_MANAGER')")
    public List<DictionaryItemDto> getAll() { return svc.getProjectTypes(); }

    @PostMapping
    public ResponseEntity<DictionaryItemDto> create(@Valid @RequestBody DictionaryRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.createProjectType(req));
    }

    @PutMapping("/{id}")
    public DictionaryItemDto update(@PathVariable Integer id, @Valid @RequestBody DictionaryRequest req) {
        return svc.updateProjectType(id, req);
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<Void> toggle(@PathVariable Integer id) {
        svc.toggleProjectType(id); return ResponseEntity.ok().build();
    }
}
