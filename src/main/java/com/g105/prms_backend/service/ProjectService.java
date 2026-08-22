package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.project.CreateProjectRequest;
import com.g105.prms_backend.model.dto.project.ProjectDto;
import com.g105.prms_backend.model.dto.project.ProjectStaffDto;
import com.g105.prms_backend.model.dto.project.UpdateProjectRequest;
import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectTypeRepository;

import lombok.RequiredArgsConstructor;

/**
 * FT-21 / FT-29 — Project management cho PM. PM chỉ thao tác dự án mình sở hữu
 * (owner_pm_id = current). Soft-delete theo Soft Deletion Policy (TDS).
 */
@Service
@RequiredArgsConstructor
public class ProjectService {

    // Khớp DB chk_project_status: CREATED|PENDING|ACTIVE|DELAYED|CANCELLED|FULFILLED|REACTIVATED.
    // "Hoàn thành" ánh xạ FULFILLED (DB không có COMPLETED).
    private static final Set<String> VALID_STATUS = Set.of("ACTIVE", "FULFILLED", "CANCELLED");

    /** Múi giờ Hà Nội — mốc thời điểm đóng dự án hiển thị cho người dùng theo giờ VN. */
    private static final java.time.ZoneId HANOI = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    private final ProjectRepository projectRepo;
    private final CurrentUserService currentUser;
    private final AzureDevOpsClient azureClient;
    /** BF-03: dùng để lấy tên loại dự án cho DTO. */
    private final ProjectTypeRepository projectTypeRepo;
    /** Nguồn "ai đang tham gia dự án" — cùng truy vấn với luồng giao task (SCR-30). */
    private final AssignmentRepository assignmentRepo;

    public List<ProjectDto> listMine() {
        // SCR-27: Director xem read-only TOÀN BỘ dự án; PM chỉ thấy dự án mình sở hữu.
        if (currentUser.hasRole("DIRECTOR")) {
            return projectRepo.findByDeletedFalseOrderByCreatedAtDesc().stream()
                    .map(this::toDto)
                    .collect(Collectors.toList());
        }
        Integer me = currentUser.getStaff().getStaffId();
        return projectRepo.findByOwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public ProjectDto get(Long id) {
        return toDto(requireOwned(id));
    }

    /**
     * Danh sách NHÂN SỰ đang tham gia các dự án PM sở hữu: mỗi dòng là một phân bổ
     * chính thức (CONFIRMED/ACTIVE, sinh từ yêu cầu nguồn lực đã duyệt — cùng bộ
     * điều kiện với luồng giao task ở SCR-30). Chỉ đọc, gom theo dự án của PM hiện
     * tại. Một người có thể xuất hiện nhiều dòng nếu tham gia nhiều dự án/đợt.
     */
    public List<ProjectStaffDto> projectStaff() {
        Integer me = currentUser.getStaff().getStaffId();
        List<ProjectStaffDto> out = new ArrayList<>();
        for (Project p : projectRepo.findByOwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(me)) {
            for (Allocation a : assignmentRepo.findTaskAssignableByProject(p.getProjectId())) {
                Staff s = a.getStaff();
                out.add(ProjectStaffDto.builder()
                        .projectId(p.getProjectId())
                        .projectName(p.getProjectName())
                        .staffId(s != null ? s.getStaffId() : null)
                        .fullName(s != null ? s.getFullName() : null)
                        .employeeCode(s != null ? s.getEmployeeCode() : null)
                        .jobPositionName(s != null && s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                        .jobLevelName(s != null && s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                        .allocationPercent(a.getAllocationPercent())
                        .startDate(a.getStartDate())
                        .endDate(a.getEndDate())
                        .status(a.getStatus())
                        .build());
            }
        }
        return out;
    }

    @Transactional
    public ProjectDto create(CreateProjectRequest req) {
        validateProjectDates(req.getStartDate(), req.getEndDate());
        String azureKey = blankToNull(req.getAzureDevopsProjectId());
        String azureNote = null;
        // Mặc định BẬT tạo project Azure (createAzureProject null hoặc true); PM có thể bỏ chọn.
        boolean wantAzure = req.getCreateAzureProject() == null
                || Boolean.TRUE.equals(req.getCreateAzureProject());
        if (azureKey == null && wantAzure && azureClient.isConfigured()) {
            try {
                azureKey = azureClient.createProject(req.getProjectName(), null);
            } catch (Exception ex) {
                // Azure lỗi (vd PAT sai/hết hạn) KHÔNG chặn việc tạo dự án PRMS.
                azureNote = "Tạo project Azure thất bại: " + ex.getMessage()
                        + " — dự án PRMS vẫn được tạo, có thể liên kết/tạo Azure lại sau.";
            }
        }
        Project project = Project.builder()
                .projectName(req.getProjectName())
                .ownerPm(currentUser.getStaff())
                .status(normalizeStatus(req.getStatus()))
                .azureDevopsProjectId(azureKey)
                .description(req.getDescription())
                .projectTypeId(req.getProjectTypeId()) // null → prePersist mặc định = 1
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .deleted(false)
                .build();
        ProjectDto dto = toDto(projectRepo.save(project));
        dto.setAzureSyncNote(azureNote);
        return dto;
    }

    @Transactional
    public ProjectDto update(Long id, UpdateProjectRequest req) {
        Project project = requireOwned(id);
        java.time.LocalDate start = req.getStartDate() != null ? req.getStartDate() : project.getStartDate();
        java.time.LocalDate end = req.getEndDate() != null ? req.getEndDate() : project.getEndDate();
        validateProjectDates(start, end);
        if (req.getProjectName() != null && !req.getProjectName().isBlank()) {
            project.setProjectName(req.getProjectName());
        }
        if (req.getStatus() != null) {
            project.setStatus(normalizeStatus(req.getStatus()));
        }
        if (req.getAzureDevopsProjectId() != null) {
            project.setAzureDevopsProjectId(blankToNull(req.getAzureDevopsProjectId()));
        }
        if (req.getStartDate() != null) project.setStartDate(req.getStartDate());
        if (req.getEndDate() != null) project.setEndDate(req.getEndDate());
        if (req.getDescription() != null) project.setDescription(req.getDescription());
        if (req.getProjectTypeId() != null) project.setProjectTypeId(req.getProjectTypeId());
        return toDto(projectRepo.save(project));
    }

    @Transactional
    public void delete(Long id) {
        Project project = requireOwned(id);
        project.setDeleted(true);
        projectRepo.save(project);
    }

    /**
     * PM tự đóng dự án: hạn hoàn thành chỉ là dự đoán nên chính PM chốt đóng. Đặt
     * trạng thái FULFILLED và ghi mốc thời điểm đóng (giờ Hà Nội) để hiển thị.
     */
    @Transactional
    public ProjectDto closeProject(Long id) {
        Project project = requireOwned(id);
        project.setStatus("FULFILLED");
        project.setClosedAt(OffsetDateTime.now(HANOI));
        return toDto(projectRepo.save(project));
    }

    /** PM kích hoạt lại một dự án đã đóng: về ACTIVE và xoá mốc thời điểm đóng. */
    @Transactional
    public ProjectDto reactivateProject(Long id) {
        Project project = requireOwned(id);
        project.setStatus("ACTIVE");
        project.setClosedAt(null);
        return toDto(projectRepo.save(project));
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private Project requireOwned(Long id) {
        Project project = projectRepo.findById(id)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));
        Integer me = currentUser.getStaff().getStaffId();
        if (project.getOwnerPm() == null || !me.equals(project.getOwnerPm().getStaffId())) {
            throw new AppException("Bạn không phải PM sở hữu dự án này", HttpStatus.FORBIDDEN);
        }
        return project;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "ACTIVE";
        String s = status.trim().toUpperCase();
        if (!VALID_STATUS.contains(s)) {
            throw new AppException("Trạng thái dự án không hợp lệ (ACTIVE/FULFILLED/CANCELLED)",
                    HttpStatus.BAD_REQUEST);
        }
        return s;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private void validateProjectDates(java.time.LocalDate start, java.time.LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new AppException("Ngày kết thúc dự án phải lớn hơn hoặc bằng ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
    }

    private ProjectDto toDto(Project p) {
        String typeName = p.getProjectTypeId() == null ? null
                : projectTypeRepo.findById(p.getProjectTypeId())
                        .map(t -> t.getName()).orElse(null);
        return ProjectDto.builder()
                .projectId(p.getProjectId())
                .projectName(p.getProjectName())
                .description(p.getDescription())
                .projectTypeId(p.getProjectTypeId())
                .projectTypeName(typeName)
                .status(p.getStatus())
                .azureDevopsProjectId(p.getAzureDevopsProjectId())
                .ownerPmId(p.getOwnerPm() != null ? p.getOwnerPm().getStaffId() : null)
                .ownerPmName(p.getOwnerPm() != null ? p.getOwnerPm().getFullName() : null)
                .startDate(p.getStartDate())
                .endDate(p.getEndDate())
                .closedAt(p.getClosedAt())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
