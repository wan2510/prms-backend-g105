package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.planning.CreateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.CreateScopeItemRequest;
import com.g105.prms_backend.model.dto.planning.MilestoneDto;
import com.g105.prms_backend.model.dto.planning.ScopeItemDto;
import com.g105.prms_backend.model.dto.planning.UpdateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.UpdateScopeItemRequest;
import com.g105.prms_backend.model.entity.ProjectMilestone;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectScope;
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;

import lombok.RequiredArgsConstructor;

/**
 * SCR-29 (UC-21 ProjectMilestone, UC-22 Scope, FT-23) — Planning List.
 *
 * Phân quyền (FDS Display Conditions):
 * - PM: xem & sửa planning của CHỈ dự án mình sở hữu.
 * - Director: xem read-only mọi dự án (chỉ qua endpoint GET).
 *
 */
@Service
@RequiredArgsConstructor
public class PlanningService {

    private static final Set<String> VALID_STATUS =
            Set.of("PENDING", "IN_PROGRESS", "COMPLETED", "DELAYED", "CANCELLED");

    private final MilestoneRepository milestoneRepo;
    private final ProjectScopeRepository scopeRepo;
    private final ProjectRepository projectRepo;
    private final CurrentUserService currentUser;
    /** BF-03/UC-30: đồng bộ scope & milestone sang Azure (an toàn, không chặn nghiệp vụ). */
    private final AzureDevOpsClient azure;

    // ── ProjectMilestone (UC-21) ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<MilestoneDto> listMilestones(Long projectId) {
        readableProject(projectId); // kiểm tra quyền đọc (PM own / Director all)
        return milestoneRepo.findByProject_ProjectIdAndDeletedFalseOrderByStartDateAsc(projectId)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public MilestoneDto createMilestone(CreateMilestoneRequest req) {
        Project project = ownedProject(req.getProjectId());
        // UC-21: tạo mới không được đặt ngày bắt đầu trong quá khứ.
        if (req.getStartDate() != null && req.getStartDate().isBefore(java.time.LocalDate.now())) {
            throw new AppException("Không được tạo milestone với ngày trong quá khứ", HttpStatus.BAD_REQUEST);
        }
        validateMilestoneDates(project, req.getStartDate(), req.getEndDate());
        ProjectMilestone m = ProjectMilestone.builder()
                .project(project)
                .name(req.getName())
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .description(req.getDescription())
                .status("PENDING")
                .deleted(false)
                .build();
        ProjectMilestone saved = milestoneRepo.save(m);
        // BF-03 (step 8.3): "Synchronizes with Azure" — bước tự động khi tạo milestone.
        pushMilestoneToAzureSafe(saved);
        return toDto(saved);
    }

    @Transactional
    public MilestoneDto updateMilestone(Long id, UpdateMilestoneRequest req) {
        ProjectMilestone m = milestoneRepo.findById(id)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy milestone", HttpStatus.NOT_FOUND));
        ownedProject(m.getProject().getProjectId()); // PM sở hữu dự án chứa milestone

        validateMilestoneDates(m.getProject(), req.getStartDate(), req.getEndDate());

        m.setName(req.getName());
        m.setStartDate(req.getStartDate());
        m.setEndDate(req.getEndDate());
        m.setDescription(req.getDescription());
        if (req.getStatus() != null) m.setStatus(normalizeStatus(req.getStatus()));
        m.setUpdatedAt(OffsetDateTime.now());
        return toDto(milestoneRepo.save(m));
    }

    // ── Scope (UC-22) ───────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ScopeItemDto> listScopeItems(Long projectId) {
        readableProject(projectId);
        return scopeRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtAsc(projectId)
                .stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public ScopeItemDto createScopeItem(CreateScopeItemRequest req) {
        Project project = ownedProject(req.getProjectId());
        ProjectScope s = ProjectScope.builder()
                .project(project)
                .description(req.getDescription())
                .inScope(Boolean.TRUE.equals(req.getInScope()))
                .notes(req.getNotes())
                .deleted(false)
                .build();
        ProjectScope saved = scopeRepo.save(s);
        // BF-03 (step 7.3): "Synchronizes with Azure" — bước tự động khi tạo scope.
        pushScopeToAzureSafe(saved);
        return toDto(saved);
    }

    @Transactional
    public ScopeItemDto updateScopeItem(Long id, UpdateScopeItemRequest req) {
        ProjectScope s = scopeRepo.findById(id)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy scope item", HttpStatus.NOT_FOUND));
        ownedProject(s.getProject().getProjectId());

        s.setDescription(req.getDescription());
        s.setInScope(Boolean.TRUE.equals(req.getInScope()));
        s.setNotes(req.getNotes());
        s.setUpdatedAt(OffsetDateTime.now());
        return toDto(scopeRepo.save(s));
    }

    // ── BF-03/UC-30: đồng bộ Azure (an toàn, GBR-08: lỗi sync KHÔNG chặn nghiệp vụ) ──

    /** Tạo work item "Feature" bên Azure cho milestone nếu dự án đã liên kết & Azure đã cấu hình. */
    private void pushMilestoneToAzureSafe(ProjectMilestone m) {
        Project project = m.getProject();
        String azureProjectId = project != null ? project.getAzureDevopsProjectId() : null;
        if (!azure.isConfigured() || azureProjectId == null || azureProjectId.isBlank()) {
            m.setAzureSyncStatus("NOT_SYNCED");
            milestoneRepo.save(m);
            return;
        }
        try {
            var wi = azure.createWorkItem(azureProjectId, "Feature", m.getName(),
                    m.getDescription() != null ? m.getDescription() : "");
            if (wi != null && wi.getId() != null) {
                m.setAzureWorkItemId(wi.getId());
                m.setAzureSyncStatus("SYNCED");
            } else {
                m.setAzureSyncStatus("NOT_SYNCED");
            }
        } catch (Exception e) {
            m.setAzureSyncStatus("FAILED");
        }
        milestoneRepo.save(m);
    }

    /** Tạo work item "User Story" bên Azure cho scope item nếu dự án đã liên kết & Azure đã cấu hình. */
    private void pushScopeToAzureSafe(ProjectScope s) {
        Project project = s.getProject();
        String azureProjectId = project != null ? project.getAzureDevopsProjectId() : null;
        if (!azure.isConfigured() || azureProjectId == null || azureProjectId.isBlank()) {
            s.setAzureSyncStatus("NOT_SYNCED");
            scopeRepo.save(s);
            return;
        }
        try {
            var wi = azure.createWorkItem(azureProjectId, "User Story", s.getDescription(),
                    s.getNotes() != null ? s.getNotes() : "");
            if (wi != null && wi.getId() != null) {
                s.setAzureWorkItemId(wi.getId());
                s.setAzureSyncStatus("SYNCED");
            } else {
                s.setAzureSyncStatus("NOT_SYNCED");
            }
        } catch (Exception e) {
            s.setAzureSyncStatus("FAILED");
        }
        scopeRepo.save(s);
    }

    // ── helpers phân quyền ──────────────────────────────────────────────

    /** Đọc: Director xem mọi dự án; PM chỉ dự án mình sở hữu. */
    private Project readableProject(Long projectId) {
        Project project = projectRepo.findById(projectId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));
        if (currentUser.hasRole("DIRECTOR")) return project;
        Integer me = currentUser.getStaff().getStaffId();
        if (project.getOwnerPm() == null || !me.equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM của dự án này", HttpStatus.FORBIDDEN);
        }
        return project;
    }

    /** Ghi: chỉ PM sở hữu dự án (Director không đến được — controller chặn ở method). */
    private Project ownedProject(Long projectId) {
        Project project = projectRepo.findById(projectId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));
        Integer me = currentUser.getStaff().getStaffId();
        if (project.getOwnerPm() == null || !me.equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM sở hữu dự án này", HttpStatus.FORBIDDEN);
        }
        return project;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "PENDING";
        String s = status.trim().toUpperCase();
        if (!VALID_STATUS.contains(s)) {
            throw new AppException("Trạng thái milestone không hợp lệ (PENDING/IN_PROGRESS/COMPLETED/DELAYED/CANCELLED)",
                    HttpStatus.BAD_REQUEST);
        }
        return s;
    }

    /** UC-21 BR-01: milestone không vượt timeline project và end không trước start. */
    private void validateMilestoneDates(Project project, java.time.LocalDate start, java.time.LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw new AppException("Ngày kết thúc milestone phải lớn hơn hoặc bằng ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
        if (project.getStartDate() != null && start.isBefore(project.getStartDate())
                || project.getEndDate() != null && end.isAfter(project.getEndDate())) {
            throw new AppException("Thời gian milestone phải nằm trong lịch dự án", HttpStatus.BAD_REQUEST);
        }
    }

    private MilestoneDto toDto(ProjectMilestone m) {
        return MilestoneDto.builder()
                .milestoneId(m.getMilestoneId())
                .projectId(m.getProject() != null ? m.getProject().getProjectId() : null)
                .projectName(m.getProject() != null ? m.getProject().getProjectName() : null)
                .name(m.getName())
                .startDate(m.getStartDate())
                .endDate(m.getEndDate())
                .description(m.getDescription())
                .status(m.getStatus())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private ScopeItemDto toDto(ProjectScope s) {
        return ScopeItemDto.builder()
                .scopeId(s.getScopeId())
                .projectId(s.getProject() != null ? s.getProject().getProjectId() : null)
                .projectName(s.getProject() != null ? s.getProject().getProjectName() : null)
                .description(s.getDescription())
                .inScope(s.isInScope())
                .notes(s.getNotes())
                .createdAt(s.getCreatedAt())
                .build();
    }
}
