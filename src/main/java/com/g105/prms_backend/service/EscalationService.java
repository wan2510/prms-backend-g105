package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.escalation.CreateEscalationRequest;
import com.g105.prms_backend.model.dto.escalation.DirectorDecisionRequest;
import com.g105.prms_backend.model.dto.escalation.EscalationDto;
import com.g105.prms_backend.model.dto.escalation.ImplementRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/** Director escalation workflow, backed by its own `escalation_case` table
 *  (separate from `conflict_case`, per current DB schema). */
@Service
@RequiredArgsConstructor
public class EscalationService {

    private final EscalationCaseRepository escalationRepo;
    private final ConflictCaseRepository conflictRepo;
    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;
    private final NotificationService notifications;       // FT-22

    private Account currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
    }

    private Staff currentStaff() {
        return currentAccount().getStaff();
    }

    private List<String> involvedProjects(Integer staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName())
            .distinct().collect(Collectors.toList());
    }

    private void audit(String action, EscalationCase e, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
            .actorAccount(currentAccount())
            .entityType("EscalationCase")
            .entityId(String.valueOf(e.getEscalationCaseId()))
            .action(action)
            .oldValue(oldValue)
            .newValue(newValue)
            .build());
    }

    /**
     * UC-37 — báo kết quả cho PM, Team Lead và Giám đốc.
     *
     * PM lấy theo các dự án nhân sự đang được phân bổ (cùng cách
     * ConflictService xác định bên liên quan); TL lấy qua phòng ban của nhân sự.
     */
    private void notifyOutcome(EscalationCase e, String title, String detail) {
        Conflict c = e.getConflictCase();
        if (c == null || c.getStaff() == null) return;
        Staff subject = c.getStaff();
        String msg = "Xung đột của " + subject.getFullName() + ": " + detail;

        List<Integer> pmIds = assignmentRepo.findActiveByStaff(subject.getStaffId()).stream()
            .map(a -> a.getProject().getOwnerPm())
            .filter(pm -> pm != null)
            .map(Staff::getStaffId)
            .distinct().collect(Collectors.toList());

        notifications.notifyStaffIds(pmIds, NotificationService.EVT_ESCALATION_DECIDED, title, msg);
        if (subject.getTeam() != null && subject.getTeam().getTeamLead() != null) {
            notifications.notifyStaff(subject.getTeam().getTeamLead().getStaffId(),
                NotificationService.EVT_ESCALATION_DECIDED, title, msg);
        }
        notifications.notifyRole("DIRECTOR", NotificationService.EVT_ESCALATION_DECIDED, title, msg);
    }

    private EscalationDto toDto(EscalationCase e) {
        Conflict c = e.getConflictCase();
        return EscalationDto.builder()
            .escalationId(e.getEscalationCaseId())
            .conflictCaseId(c.getConflictCaseId())
            .affectedStaffName(c.getStaff().getFullName())
            .submittedByName(e.getCreatedByRm() != null ? e.getCreatedByRm().getFullName() : null)
            .involvedProjects(involvedProjects(c.getStaff().getStaffId()))
            .finalAnalysis(e.getFinalAnalysis())
            .recommendedOption(e.getRecommendedOption())
            .conflictDescription(c.getDescription())
            .directorDecision(e.getDirectorDecision())
            .createdAt(e.getCreatedAt())
            .decidedAt(e.getDecisionAt())
            .status(e.getStatus())
            .build();
    }

    @Transactional
    public EscalationDto escalate(CreateEscalationRequest req) {
        var c = conflictRepo.findById(req.getConflictCaseId())
            .orElseThrow(() -> new AppException("Không tìm thấy vụ việc xung đột", HttpStatus.NOT_FOUND));
        if (!"Escalated".equals(c.getStatus())) {
            c.setStatus("Escalated");
            c.setUpdatedAt(OffsetDateTime.now());
            conflictRepo.save(c);
        }

        EscalationCase e = EscalationCase.builder()
            .conflictCase(c)
            .createdByRm(currentStaff())
            .recommendedOption(req.getRecommendedOption())
            .finalAnalysis(req.getFinalAnalysis())
            .status("PENDING")
            .build();
        var saved = escalationRepo.save(e);

        audit("ESCALATE", saved, null, "{\"recommendedOption\":\"" + req.getRecommendedOption() + "\"}");

        // UC-36 — Director được báo trực tiếp để đề xuất/bỏ phiếu.
        notifications.notifyRole("DIRECTOR", NotificationService.EVT_CONFLICT_ESCALATED,
            "Xung đột được đẩy lên Giám đốc",
            "Xung đột của " + c.getStaff().getFullName()
                + " chưa đạt đồng thuận. RM đề xuất: " + req.getRecommendedOption()
                + ". Cần quyết định của Giám đốc.");

        return toDto(saved);
    }

    /**
     * RM sửa lại phân tích / phương án đề xuất khi Director CHƯA quyết. Sau khi có
     * quyết định thì khoá hẳn — GBR-05 đã cấm sửa quyết định, nên cũng không được
     * sửa ngầm cái mà Director đã dựa vào để quyết.
     */
    @Transactional
    public EscalationDto update(Long id, CreateEscalationRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));

        if (e.getDirectorDecision() != null) {
            throw new AppException(
                "Director đã ra quyết định — không sửa được nội dung escalation nữa (GBR-05)",
                HttpStatus.CONFLICT);
        }
        Staff me = currentStaff();
        if (e.getCreatedByRm() == null
                || !e.getCreatedByRm().getStaffId().equals(me.getStaffId())) {
            throw new AppException("Bạn chỉ sửa được escalation do chính mình gửi",
                HttpStatus.FORBIDDEN);
        }
        // Dùng lại CreateEscalationRequest nên body vẫn mang conflictCaseId. Đổi
        // conflict thì phải tạo escalation mới — báo lỗi rõ thay vì bỏ qua âm thầm.
        if (req.getConflictCaseId() != null
                && !req.getConflictCaseId().equals(e.getConflictCase().getConflictCaseId())) {
            throw new AppException(
                "Không đổi được conflict của escalation đã gửi — hãy tạo escalation mới.",
                HttpStatus.BAD_REQUEST);
        }

        e.setRecommendedOption(req.getRecommendedOption());
        e.setFinalAnalysis(req.getFinalAnalysis());
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        audit("UPDATE", saved, null,
            "{\"recommendedOption\":\"" + req.getRecommendedOption().replace("\"", "'") + "\"}");
        return toDto(saved);
    }

    public List<EscalationDto> list(String status) {
        List<EscalationCase> cases = (status != null && !status.isBlank())
            ? escalationRepo.findByStatusOrderByCreatedAtDesc(status)
            : escalationRepo.findAllByOrderByCreatedAtDesc();
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    public EscalationDto detail(Long id) {
        return toDto(escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND)));
    }

    @Transactional
    public EscalationDto recordDirectorDecision(Long id, DirectorDecisionRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() != null)
            throw new AppException("Quyết định đã được ghi nhận và không thể thay đổi (GBR-05)", HttpStatus.CONFLICT);

        // BF-06 (step 7): Director bỏ phiếu đồng ý phương án khuyến nghị của RM,
        // HOẶC tự ra phán quyết mới bằng văn bản.
        String decisionText;
        if (req.isApproveRecommended()) {
            String rec = e.getRecommendedOption();
            if (rec == null || rec.isBlank())
                throw new AppException("Vụ việc chưa có phương án khuyến nghị để bỏ phiếu đồng ý.", HttpStatus.BAD_REQUEST);
            decisionText = "[ĐỒNG Ý PHƯƠNG ÁN KHUYẾN NGHỊ] " + rec;
        } else {
            if (req.getDecisionText() == null || req.getDecisionText().isBlank())
                throw new AppException("Nhập nội dung phán quyết, hoặc chọn đồng ý phương án khuyến nghị.", HttpStatus.BAD_REQUEST);
            decisionText = req.getDecisionText().trim();
        }

        e.setDirectorDecision(decisionText);
        e.setDecisionAt(OffsetDateTime.now());
        e.setStatus("DECIDED");
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        audit("APPROVE", saved, null, "{\"directorDecision\":\"" + decisionText.replace("\"", "'") + "\"}");
        notifyOutcome(saved, "Giám đốc đã ra quyết định", decisionText);   // UC-37
        return toDto(saved);
    }

    @Transactional
    public EscalationDto implementDecision(Long id, ImplementRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy dữ liệu", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() == null)
            throw new AppException("Director chưa ra quyết định cho vụ việc này", HttpStatus.BAD_REQUEST);

        String oldStatus = e.getStatus();
        e.setDecisionRationale(req.getImplementationNotes());
        e.setStatus("CLOSED");
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        var c = saved.getConflictCase();
        c.setStatus("Closed");
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);

        audit("UPDATE", saved,
            "{\"status\":\"" + oldStatus + "\"}",
            "{\"status\":\"CLOSED\",\"implementationNotes\":\"" + req.getImplementationNotes().replace("\"", "'") + "\"}");
        notifyOutcome(saved, "Xung đột đã được xử lý xong", req.getImplementationNotes());   // UC-37
        return toDto(saved);
    }
}
