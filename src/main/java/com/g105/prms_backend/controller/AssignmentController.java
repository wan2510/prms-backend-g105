package com.g105.prms_backend.controller;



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
public class AssignmentController {

    private final AssignmentService assignmentService;

    /**
     * BF-05 (step 6): PM chia/điều chỉnh phân bổ thành các đoạn; RM cũng được phép.
     * (Trước đây khoá RM-only ở cấp class — mở cho PM đúng luồng docs.)
     */
    @PatchMapping("/{assignmentId}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER')")
    public ResponseEntity<Void> updateAssignment(
            @PathVariable Long assignmentId,
            @Valid @RequestBody UpdateAssignmentRequest req) {
        assignmentService.updateAssignment(assignmentId, req);
        return ResponseEntity.ok().build();
    }

    /**
     * BF-05 (step 6): TL đề xuất thay nhân sự khác; RM cũng được phép.
     */
    @PostMapping("/{assignmentId}/substitute")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','TEAM_LEAD')")
    public ResponseEntity<Void> substituteAssignment(
            @PathVariable Long assignmentId,
            @Valid @RequestBody SubstituteAssignmentRequest req) {
        assignmentService.substituteAssignment(assignmentId, req);
        return ResponseEntity.ok().build();
    }
}