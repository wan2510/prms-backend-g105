package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.requirement.CreateResourceRequirementRequest;
import com.g105.prms_backend.model.entity.ResourcePlan;
import com.g105.prms_backend.model.entity.ResourcePlan.ResourcePlanSkillSet;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ResourcePlanRepository;
import com.g105.prms_backend.repository.SkillsetRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResourceRequirementService {

    private final ResourcePlanRepository resourcePlanRepo;
    private final ProjectRepository projectRepo;
    private final SkillsetRepository skillsetRepo;

    /**
     * Lấy danh sách phiếu yêu cầu/kế hoạch nguồn lực từ Database
     */
    public List<ResourcePlan> getRequirements(String status) {
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            return resourcePlanRepo.findByStatusIgnoreCaseAndIsDeletedFalseOrderByCreatedAtDesc(status);
        }
        return resourcePlanRepo.findByIsDeletedFalseOrderByCreatedAtDesc();
    }

    /**
     * Lập hồ sơ yêu cầu bổ sung nguồn lực (Lưu bản nháp - DRAFT)
     */
    @Transactional
    public ResourcePlan createRequirement(CreateResourceRequirementRequest req) {
        var project = projectRepo.findById(req.getProjectId())
            .orElseThrow(() -> new AppException("Dự án liên kết không tồn tại", HttpStatus.NOT_FOUND));

        // Tự động quét từ điển để ánh xạ chuỗi văn bản kỹ năng sang mã định danh UUID tương ứng
        UUID targetSkillId = skillsetRepo.findAll().stream()
            .filter(s -> s.getName().equalsIgnoreCase(req.getSkills().get(0).getSkillName()))
            .map(s -> s.getSkillsetId())
            .findFirst()
            .orElse(UUID.randomUUID());

        // Khởi dựng thực thể kế hoạch đồng bộ cấu trúc SQL Server
        ResourcePlan plan = ResourcePlan.builder()
            .resourcePlanId(UUID.randomUUID())
            .project(project)
            .title(req.getTitle())
            .quantity((short) req.getHeadcount()) // <-- FIX 1: Ép kiểu sang short để khớp hoàn toàn với SMALLINT của DB
            .priority(req.getPriority() != null ? req.getPriority().toUpperCase() : "MEDIUM")
            .plannedStartDate(req.getNeededBy())
            .plannedEndDate(req.getNeededBy())
            .justification(req.getJustification())
            .status("DRAFT")
            .isDeleted(false)
            .createdAt(OffsetDateTime.now())
            .updatedAt(OffsetDateTime.now())
            .build();

        // FIX 2: Ép kiểu giá trị 3 sang (short) để nạp vào thuộc tính minProficiency (SMALLINT) của bảng nối N-N
        plan.getSkills().add(new ResourcePlanSkillSet(targetSkillId, (short) 3, true));

        return resourcePlanRepo.save(plan);
    }

    /**
     * Gửi chính thức phiếu yêu cầu lên Director phê duyệt (DRAFT -> SUBMITTED)
     */
    @Transactional
    public void submitRequirement(UUID id) {
        ResourcePlan plan = resourcePlanRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy bản ghi kế hoạch bổ sung nguồn lực", HttpStatus.NOT_FOUND));
        plan.setStatus("SUBMITTED");
        plan.setUpdatedAt(OffsetDateTime.now());
        resourcePlanRepo.save(plan);
    }

    /**
     * Thu hồi khẩn cấp yêu cầu đang chờ duyệt về trạng thái sửa đổi bản nháp
     */
    @Transactional
    public void recallRequirement(UUID id) {
        ResourcePlan plan = resourcePlanRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy bản ghi kế hoạch bổ sung nguồn lực", HttpStatus.NOT_FOUND));
        plan.setStatus("DRAFT");
        plan.setUpdatedAt(OffsetDateTime.now());
        resourcePlanRepo.save(plan);
    }
}