package com.g105.prms_backend.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.assignment.SubstituteAssignmentRequest;
import com.g105.prms_backend.model.dto.assignment.UpdateAssignmentRequest;
import com.g105.prms_backend.service.AssignmentService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/assignments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('RESOURCE_MANAGER')") // Chỉ có Resource Manager mới có quyền can thiệp cấu trúc phân công này
public class AssignmentController {

    private final AssignmentService assignmentService;

    @PatchMapping("/{assignmentId}")
    public ResponseEntity<Void> updateAssignment(
            @PathVariable UUID assignmentId,
            @Valid @RequestBody UpdateAssignmentRequest req) {
        assignmentService.updateAssignment(assignmentId, req);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{assignmentId}/substitute")
    public ResponseEntity<Void> substituteAssignment(
            @PathVariable UUID assignmentId,
            @Valid @RequestBody SubstituteAssignmentRequest req) {
        assignmentService.substituteAssignment(assignmentId, req);
        return ResponseEntity.ok().build();
    }
}