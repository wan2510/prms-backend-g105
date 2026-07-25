package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Report;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ReportRepository;
import com.g105.prms_backend.repository.ReportTypeRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepo;
    private final ReportTypeRepository reportTypeRepo;
    private final ProjectRepository projectRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;

    private UserAccount currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
    }

    private StaffMember currentStaff() {
        return currentAccount().getStaff();
    }

    private void audit(String action, Long reportId, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
                .actorAccount(currentAccount())
                .entityType("Report")
                .entityId(String.valueOf(reportId))
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .build());
    }

    private ReportDto toDto(Report r) {
        return ReportDto.builder()
                .reportId(r.getReportId())
                .type(r.getReportType() != null ? r.getReportType().getCode() : null)
                .typeName(r.getReportType() != null ? r.getReportType().getName() : null)
                .projectName(r.getProject() != null ? r.getProject().getProjectName() : null)
                .projectId(r.getProject() != null ? r.getProject().getProjectId() : null)
                .senderName(r.getSenderStaff() != null ? r.getSenderStaff().getFullName() : null)
                .senderStaffId(r.getSenderStaff() != null ? r.getSenderStaff().getStaffId() : null)
                .summary(r.getSummary())
                .status(r.getStatus())
                .reviewedByName(r.getReviewedBy() != null ? r.getReviewedBy().getFullName() : null)
                .reviewNote(r.getReviewNote())
                .reviewedAt(r.getReviewedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    /**
     * SCR-39/42 Display Condition — data scope theo role (FDS):
     * [TL] team mình, [PM] dự án mình sở hữu (+ report do chính mình gửi),
     * [RM, HR, Director] toàn trung tâm.
     */
    private boolean inScope(Report r, String roleCode, StaffMember me) {
        if (!"TEAM_LEAD".equals(roleCode) && !"PROJECT_MANAGER".equals(roleCode)) return true;
        if (me == null) return false;
        boolean own = r.getSenderStaff() != null
                && me.getStaffId().equals(r.getSenderStaff().getStaffId());
        if (own) return true;
        if ("TEAM_LEAD".equals(roleCode)) {
            return me.getTeam() != null && r.getSenderStaff() != null
                    && r.getSenderStaff().getTeam() != null
                    && me.getTeam().getTeamId().equals(r.getSenderStaff().getTeam().getTeamId());
        }
        // PROJECT_MANAGER: report gắn với dự án mình sở hữu
        return r.getProject() != null && r.getProject().getOwnerPm() != null
                && me.getStaffId().equals(r.getProject().getOwnerPm().getStaffId());
    }

    public List<ReportDto> list(String status, String type, Long projectId) {
        UserAccount account = currentAccount();
        String roleCode = account.getRole().getCode();
        StaffMember me = account.getStaff();
        return reportRepo.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> inScope(r, roleCode, me))
                .filter(r -> status == null || status.isBlank() || status.equalsIgnoreCase(r.getStatus()))
                .filter(r -> type == null || type.isBlank()
                        || (r.getReportType() != null && type.equalsIgnoreCase(r.getReportType().getCode())))
                .filter(r -> projectId == null
                        || (r.getProject() != null && projectId.equals(r.getProject().getProjectId())))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public ReportDto detail(Long id) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));
        UserAccount account = currentAccount();
        if (!inScope(r, account.getRole().getCode(), account.getStaff())) {
            throw new AppException("Báo cáo này ngoài phạm vi dữ liệu của bạn", HttpStatus.FORBIDDEN);
        }
        return toDto(r);
    }

    @Transactional
    public ReportDto create(CreateReportRequest req) {
        var type = reportTypeRepo.findAll().stream()
                .filter(t -> t.getCode().equalsIgnoreCase(req.getTypeCode()))
                .findFirst()
                .orElseThrow(() -> new AppException("Loại báo cáo không hợp lệ", HttpStatus.BAD_REQUEST));

        var project = req.getProjectId() != null
                ? projectRepo.findById(req.getProjectId())
                        .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND))
                : null;

        Report r = Report.builder()
                .reportType(type)
                .project(project)
                .senderStaff(currentStaff())
                .summary(req.getSummary())
                .status("SENT")
                .build();

        return toDto(reportRepo.save(r));
    }

    /**
     * SCR-41 (UC-41) — sửa report của CHÍNH MÌNH, chỉ khi còn PENDING
     * (đã REVIEWED/REJECTED thì nội dung đã được RM xử lý, không sửa nữa).
     * Cùng field và rule với create (FDS: "Same fields and rules as SCR-40").
     */
    @Transactional
    public ReportDto update(Long id, CreateReportRequest req) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));

        StaffMember me = currentStaff();
        if (r.getSenderStaff() == null || me == null
                || !r.getSenderStaff().getStaffId().equals(me.getStaffId())) {
            throw new AppException("Chỉ được sửa báo cáo do chính bạn tạo", HttpStatus.FORBIDDEN);
        }
        if (!"SENT".equals(r.getStatus())) {
            throw new AppException("Báo cáo đã được RM xử lý, không thể sửa nữa", HttpStatus.CONFLICT);
        }

        var type = reportTypeRepo.findAll().stream()
                .filter(t -> t.getCode().equalsIgnoreCase(req.getTypeCode()))
                .findFirst()
                .orElseThrow(() -> new AppException("Loại báo cáo không hợp lệ", HttpStatus.BAD_REQUEST));
        var project = req.getProjectId() != null
                ? projectRepo.findById(req.getProjectId())
                        .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND))
                : null;

        r.setReportType(type);
        r.setProject(project);
        r.setSummary(req.getSummary());
        r.setUpdatedAt(OffsetDateTime.now());
        ReportDto dto = toDto(reportRepo.save(r));
        audit("UPDATE", id, null, "{\"typeCode\":\"" + req.getTypeCode() + "\"}");
        return dto;
    }

    /** RM duyệt/từ chối báo cáo. */
    @Transactional
    public ReportDto review(Long id, ReviewReportRequest req) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));
        if (!"SENT".equals(r.getStatus())) {
            throw new AppException("Báo cáo đã được xử lý trước đó", HttpStatus.CONFLICT);
        }
        String oldStatus = r.getStatus();
        // chk_report_status: DRAFT|SENT|RECEIVED|ARCHIVED|DELETED
        // duyệt → RECEIVED (RM đã nhận/duyệt), từ chối → ARCHIVED (lưu trữ, DB không có 'REJECTED').
        String newStatus = "APPROVE".equals(req.getAction()) ? "RECEIVED" : "ARCHIVED";
        r.setStatus(newStatus);
        r.setReviewNote(req.getReviewNote());
        r.setReviewedBy(currentStaff());
        r.setReviewedAt(OffsetDateTime.now());
        r.setUpdatedAt(OffsetDateTime.now());
        ReportDto dto = toDto(reportRepo.save(r));
        audit("REVIEW", id, "{\"status\":\"" + oldStatus + "\"}",
                "{\"status\":\"" + newStatus
                        + (req.getReviewNote() != null ? " — " + req.getReviewNote().replace("\"", "'") : "")
                        + "\"}");
        return dto;
    }
}