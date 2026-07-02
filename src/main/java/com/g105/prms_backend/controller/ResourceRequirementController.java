package com.g105.prms_backend.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.entity.ResourcePlan;
import com.g105.prms_backend.service.ResourceRequirementService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/resource-requirements")
@RequiredArgsConstructor
// Cho phép cả Resource Manager (tạo/gửi) và Director (xem/duyệt) truy cập phân hệ này
@PreAuthorize("hasAnyRole('RESOURCE_MANAGER', 'DIRECTOR')") 
public class ResourceRequirementController {

    private final ResourceRequirementService requirementService;

    /**
     * 1. Lấy danh sách Nhu cầu nguồn lực (Resource Plans) lọc theo trạng thái
     * Frontend gọi: GET /api/resource-requirements?status=DRAFT
     */
    @GetMapping
    public ResponseEntity<List<ResourcePlan>> getRequirements(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(requirementService.getRequirements(status));
    }

    /**
     * 2. Lập phiếu lập kế hoạch/yêu cầu bổ sung nguồn lực mới (Lưu bản nháp)
     * Frontend gọi: POST /api/resource-requirements
     */
    @PostMapping
    @PreAuthorize("hasRole('RESOURCE_MANAGER')") // Chỉ RM mới có quyền lập phiếu
    public ResponseEntity<ResourcePlan> createRequirement(@RequestBody CreateResourceRequirementRequest req) {
        return ResponseEntity.ok(requirementService.createRequirement(req));
    }

    /**
     * 3. Gửi chính thức yêu cầu bổ sung nhân sự lên ban Giám đốc
     * Frontend gọi: POST /api/resource-requirements/{id}/submit
     */
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> submitRequirement(@PathVariable UUID id) {
        requirementService.submitRequirement(id);
        return ResponseEntity.ok().build();
    }

    /**
     * 4. Thu hồi khẩn cấp hồ sơ yêu cầu đang chờ duyệt về trạng thái Bản nháp
     * Frontend gọi: POST /api/resource-requirements/{id}/recall
     */
    @PostMapping("/{id}/recall")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<Void> recallRequirement(@PathVariable UUID id) {
        requirementService.recallRequirement(id);
        return ResponseEntity.ok().build();
    }
}