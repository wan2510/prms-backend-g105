package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.model.entity.Report;
import com.g105.prms_backend.model.entity.ReportType;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.service.ReportRoutingConfig.Route;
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
    private final AuditService auditService;
    private final ReportRoutingConfig routingConfig;
    private final ReportDataService reportDataService;
    private final ReportDocumentService reportDocumentService;

    private Account currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
    }

    private Staff currentStaff() {
        return currentAccount().getStaff();
    }

    private void audit(String action, Long reportId, String oldValue, String newValue) {
        // Dùng AuditService dùng chung: nó (1) ánh xạ action về đúng bộ từ vựng của
        // CHECK constraint chk_audit_action (SUBMIT/REVIEW/DECISION... không nằm trong
        // danh sách hợp lệ nên nếu ghi thẳng sẽ vỡ constraint 547 và rollback cả
        // nghiệp vụ), (2) bọc value thành JSON hợp lệ cho chk_audit_*_json, và (3)
        // ghi trong transaction RIÊNG (REQUIRES_NEW) nên lỗi audit không làm hỏng
        // việc gửi/duyệt báo cáo.
        auditService.log(currentAccount(), "Report", reportId, action, oldValue, newValue);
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
                .title(r.getTitle())
                .recipientRole(r.getRecipientRole())
                .recipientRoleName(r.getRecipientRole() != null
                        ? routingConfig.roleName(r.getRecipientRole()) : null)
                .reportPeriod(r.getReportPeriod())
                .fileAvailable(r.getFilePath() != null)
                .previewAvailable(r.getPreviewPath() != null)
                .build();
    }

    /**
     * Display Condition — data scope theo role (FDS):
     * [TL] team mình, [PM] dự án mình sở hữu (+ report do chính mình gửi),
     * [RM, HR, Director] toàn trung tâm.
     */
    private boolean inScope(Report r, String roleCode, Staff me) {
        // Director duyệt nên xem tất cả; role NHẬN đúng luôn xem được báo cáo gửi cho mình.
        if ("DIRECTOR".equals(roleCode)) return true;
        if (r.getRecipientRole() != null && r.getRecipientRole().equalsIgnoreCase(roleCode)) return true;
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
        Account account = currentAccount();
        String roleCode = account.getRole().getCode();
        Staff me = account.getStaff();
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
        Account account = currentAccount();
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

        Staff me = currentStaff();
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

    // ═══════════════════ Luồng báo cáo DOCX mới (BF-07/BF-09) ═══════════════════

    /** Danh sách "Gửi báo cáo cho…": role nhận + loại báo cáo tương ứng của sender. */
    public List<Map<String, String>> routing() {
        Account acc = currentAccount();
        return routingConfig.routesForSender(acc.getRole().getCode()).stream().map(rt -> {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("recipientRole", rt.recipientRole());
            m.put("recipientRoleName", routingConfig.roleName(rt.recipientRole()));
            m.put("typeCode", rt.typeCode());
            m.put("typeName", rt.typeName());
            return m;
        }).collect(Collectors.toList());
    }

    private Route requireRoute(Account acc, String recipientRole) {
        return routingConfig.resolve(acc.getRole().getCode(), recipientRole)
                .orElseThrow(() -> new AppException(
                        "Tổ hợp gửi báo cáo không hợp lệ với vai trò của bạn", HttpStatus.BAD_REQUEST));
    }

    /** Sinh template .docx điền sẵn số liệu cho (sender hiện tại → recipientRole). */
    public byte[] generateTemplate(String recipientRole, String period) {
        Account acc = currentAccount();
        Route route = requireRoute(acc, recipientRole);
        Map<String, String> data = reportDataService.summary(route.typeCode(), acc, period);
        return reportDocumentService.generateTemplate(acc, route, data);
    }

    /** Tên file gợi ý cho template tải về. */
    public String templateFileName(String recipientRole) {
        Account acc = currentAccount();
        Route route = requireRoute(acc, recipientRole);
        return route.typeCode().toLowerCase() + "_template.docx";
    }

    /**
     * Danh mục loại báo cáo ĐANG hoạt động (do Admin cấu hình ở màn Report Type)
     * để người gửi chọn khi nộp báo cáo. Chỉ trả id/code/name — đủ dựng dropdown.
     */
    public List<Map<String, Object>> activeReportTypes() {
        return reportTypeRepo.findAll().stream()
                .filter(ReportType::isActive)
                .sorted(java.util.Comparator.comparing(
                        ReportType::getName, String.CASE_INSENSITIVE_ORDER))
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("reportTypeId", t.getReportTypeId());
                    m.put("code", t.getCode());
                    m.put("name", t.getName());
                    return m;
                })
                .toList();
    }

    /** Nộp báo cáo: validate .docx → tạo bản ghi → lưu file + cố convert PDF. */
    @Transactional
    public ReportDto submit(String recipientRole, String period, String title, String note,
                            Integer reportTypeId, byte[] docx) {
        if (docx == null || docx.length == 0) {
            throw new AppException("Chưa chọn file báo cáo", HttpStatus.BAD_REQUEST);
        }
        Account acc = currentAccount();
        Route route = requireRoute(acc, recipientRole);
        reportDocumentService.validate(docx);

        // Loại báo cáo: ưu tiên loại người gửi CHỌN (danh mục Report Type do Admin
        // cấu hình); nếu không chọn thì suy ra từ tuyến định tuyến như trước để
        // tương thích ngược.
        ReportType type = reportTypeId != null
                ? reportTypeRepo.findById(reportTypeId)
                        .filter(ReportType::isActive)
                        .orElseThrow(() -> new AppException(
                                "Loại báo cáo không tồn tại hoặc đã ngừng dùng",
                                HttpStatus.BAD_REQUEST))
                : resolveOrCreateType(route.typeCode(), route.typeName());

        Report r = reportRepo.save(Report.builder()
                .reportType(type)
                .senderStaff(acc.getStaff())
                .recipientRole(recipientRole)
                .reportPeriod(period)
                .title(title != null && !title.isBlank() ? title : type.getName())
                .summary(note)
                .status("SENT")
                .build());

        ReportDocumentService.Stored stored = reportDocumentService.store(docx, r.getReportId());
        r.setFilePath(stored.docxPath());
        r.setPreviewPath(stored.pdfPath());
        r.setUpdatedAt(OffsetDateTime.now());
        ReportDto dto = toDto(reportRepo.save(r));
        audit("SUBMIT", r.getReportId(), null,
                "{\"recipient\":\"" + recipientRole + "\",\"type\":\"" + type.getCode() + "\"}");
        return dto;
    }

    private ReportType resolveOrCreateType(String code, String name) {
        return reportTypeRepo.findAll().stream()
                .filter(t -> t.getCode().equalsIgnoreCase(code))
                .findFirst()
                .orElseGet(() -> reportTypeRepo.save(ReportType.builder()
                        .code(code).name(name).description(name).active(true).build()));
    }

    /** Director duyệt / từ chối (APPROVE → RECEIVED, REJECT → ARCHIVED). */
    @Transactional
    public ReportDto decide(Long id, String action, String reason) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));
        if (!"SENT".equals(r.getStatus())) {
            throw new AppException("Báo cáo đã được xử lý trước đó", HttpStatus.CONFLICT);
        }
        boolean approve = "APPROVE".equalsIgnoreCase(action);
        if (!approve && (reason == null || reason.isBlank())) {
            throw new AppException("Cần nhập lý do khi từ chối", HttpStatus.BAD_REQUEST);
        }
        r.setStatus(approve ? "RECEIVED" : "ARCHIVED");
        r.setReviewNote(reason);
        r.setReviewedBy(currentStaff());
        r.setReviewedAt(OffsetDateTime.now());
        r.setUpdatedAt(OffsetDateTime.now());
        ReportDto dto = toDto(reportRepo.save(r));
        audit("DECISION", id, null, "{\"status\":\"" + r.getStatus() + "\"}");
        return dto;
    }

    /** Bytes của .docx đã nộp (tải về / FE fallback render). */
    public byte[] file(Long id) {
        Report r = requireVisible(id);
        byte[] b = reportDocumentService.read(r.getFilePath());
        if (b == null) throw new AppException("Báo cáo này chưa có file đính kèm", HttpStatus.NOT_FOUND);
        return b;
    }

    /** Bytes của .pdf preview; 404 nếu môi trường không convert được (FE fallback). */
    public byte[] preview(Long id) {
        Report r = requireVisible(id);
        byte[] b = reportDocumentService.read(r.getPreviewPath());
        if (b == null) throw new AppException("Không có bản PDF preview", HttpStatus.NOT_FOUND);
        return b;
    }

    private Report requireVisible(Long id) {
        Report r = reportRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy báo cáo", HttpStatus.NOT_FOUND));
        Account acc = currentAccount();
        if (!inScope(r, acc.getRole().getCode(), acc.getStaff())) {
            throw new AppException("Báo cáo này ngoài phạm vi của bạn", HttpStatus.FORBIDDEN);
        }
        return r;
    }
}