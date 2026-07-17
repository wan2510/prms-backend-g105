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
                .senderName(r.getSenderStaff() != null ? r.getSenderStaff().getFullName() : null)
                .summary(r.getSummary())
                .status(r.getStatus())
                .reviewedByName(r.getReviewedBy() != null ? r.getReviewedBy().getFullName() : null)
                .reviewNote(r.getReviewNote())
                .reviewedAt(r.getReviewedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    public List<ReportDto> list(String status, String type, Long projectId) {
        return reportRepo.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> status == null || status.isBlank() || status.equalsIgnoreCase(r.getStatus()))
                .filter(r -> type == null || type.isBlank()
                        || (r.getReportType() != null && type.equalsIgnoreCase(r.getReportType().getCode())))
                .filter(r -> projectId == null
                        || (r.getProject() != null && projectId.equals(r.getProject().getProjectId())))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public ReportDto detail(Long id) {
        return toDto(reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND)));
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
                .status("PENDING")
                .build();

        return toDto(reportRepo.save(r));
    }

    /** RM duyệt/từ chối báo cáo. */
    @Transactional
    public ReportDto review(Long id, ReviewReportRequest req) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));
        if (!"PENDING".equals(r.getStatus())) {
            throw new AppException("Báo cáo đã được xử lý trước đó", HttpStatus.CONFLICT);
        }
        String oldStatus = r.getStatus();
        String newStatus = "APPROVE".equals(req.getAction()) ? "REVIEWED" : "REJECTED";
        r.setStatus(newStatus);
        r.setReviewNote(req.getReviewNote());
        r.setReviewedBy(currentStaff());
        r.setReviewedAt(OffsetDateTime.now());
        r.setUpdatedAt(OffsetDateTime.now());
        ReportDto dto = toDto(reportRepo.save(r));
        audit("REVIEW", id, oldStatus, newStatus + (req.getReviewNote() != null ? " — " + req.getReviewNote() : ""));
        return dto;
    }
}