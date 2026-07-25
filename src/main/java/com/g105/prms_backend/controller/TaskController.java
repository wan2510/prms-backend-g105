package com.g105.prms_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.task.CreateTaskRequest;
import com.g105.prms_backend.model.dto.task.TaskDto;
import com.g105.prms_backend.model.dto.task.TaskAssignableStaffDto;
import com.g105.prms_backend.model.dto.task.UpdateTaskRequest;
import com.g105.prms_backend.service.TaskService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** BF-03 / FT-23 — PM quản lý Task (PRMS) + sync Azure. */
@RestController
@RequestMapping("/api/pm/tasks")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PROJECT_MANAGER')")
public class TaskController {

    private final TaskService svc;

    /** SCR-28 — GET mở thêm cho Director (read-only, service tự phân nhánh theo role). */
    @GetMapping
    @PreAuthorize("hasAnyRole('PROJECT_MANAGER','DIRECTOR')")
    public List<TaskDto> list(@RequestParam(required = false) Long projectId,
                              @RequestParam(required = false) Long milestoneId) {
        return svc.list(projectId, milestoneId);
    }

    /** SCR-30: dropdown chỉ lấy staff có allocation do request TL→PM đã được duyệt. */
    @GetMapping("/assignable-staff")
    public List<TaskAssignableStaffDto> listAssignableStaff(@RequestParam Long projectId) {
        return svc.listAssignableStaff(projectId);
    }

    @PostMapping
    public ResponseEntity<TaskDto> create(@Valid @RequestBody CreateTaskRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(svc.create(req));
    }

    @PutMapping("/{id}")
    public TaskDto update(@PathVariable Long id, @Valid @RequestBody UpdateTaskRequest req) {
        return svc.update(id, req);
    }

    @PatchMapping("/{id}/status")
    public TaskDto updateStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return svc.updateStatus(id, body.get("status"));
    }

    @PostMapping("/{id}/sync")
    public TaskDto sync(@PathVariable Long id) {
        return svc.sync(id);
    }

    /** Inbound — kéo work item Azure của một dự án đã liên kết về PRMS. */
    @PostMapping("/import")
    public List<TaskDto> importFromAzure(@RequestParam Long projectId) {
        return svc.importFromAzure(projectId);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        svc.delete(id);
        return ResponseEntity.noContent().build();
    }
}
