package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.project.CreateProjectRequest;
import com.g105.prms_backend.model.dto.project.ProjectDto;
import com.g105.prms_backend.model.dto.project.ProjectStaffDto;
import com.g105.prms_backend.model.dto.project.UpdateProjectRequest;
import com.g105.prms_backend.service.ProjectService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** FT-21 / FT-29 — PM quản lý dự án của mình. */
@RestController
@RequestMapping("/api/pm/projects")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PROJECT_MANAGER')")
public class ProjectController {

    private final ProjectService svc;

    /** SCR-27 — GET mở thêm cho Director (read-only, service tự phân nhánh theo role). */
    @GetMapping
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','DIRECTOR')")
    public List<ProjectDto> list() {
        return svc.listMine();
    }

    /** Nhân sự đang tham gia các dự án PM sở hữu (phân bổ chính thức CONFIRMED/ACTIVE). */
    @GetMapping("/staff")
    public List<ProjectStaffDto> projectStaff() {
        return svc.projectStaff();
    }

    @GetMapping("/{id}")
    public ProjectDto get(@PathVariable Long id) {
        return svc.get(id);
    }

    @PostMapping
    public ResponseEntity<ProjectDto> create(@Valid @RequestBody CreateProjectRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    @PutMapping("/{id}")
    public ProjectDto update(@PathVariable Long id, @Valid @RequestBody UpdateProjectRequest req) {
        return svc.update(id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        svc.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** PM tự đóng dự án (đặt FULFILLED + ghi thời điểm đóng). */
    @PostMapping("/{id}/close")
    public ProjectDto close(@PathVariable Long id) {
        return svc.closeProject(id);
    }

    /** PM kích hoạt lại dự án đã đóng (về ACTIVE, xoá thời điểm đóng). */
    @PostMapping("/{id}/reactivate")
    public ProjectDto reactivate(@PathVariable Long id) {
        return svc.reactivateProject(id);
    }
}
