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
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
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

    private UserAccount currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
    }

    private StaffMember currentStaff() {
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

    private EscalationDto toDto(EscalationCase e) {
        ConflictCase c = e.getConflictCase();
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
            .orElseThrow(() -> new AppException("Conflict case not found", HttpStatus.NOT_FOUND));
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
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND)));
    }

    @Transactional
    public EscalationDto recordDirectorDecision(Long id, DirectorDecisionRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() != null)
            throw new AppException("Decision already recorded and cannot be changed (GBR-05)", HttpStatus.CONFLICT);

        e.setDirectorDecision(req.getDecisionText());
        e.setDecisionAt(OffsetDateTime.now());
        e.setStatus("DECIDED");
        e.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(e);

        audit("APPROVE", saved, null, "{\"directorDecision\":\"" + req.getDecisionText().replace("\"", "'") + "\"}");
        return toDto(saved);
    }

    @Transactional
    public EscalationDto implementDecision(Long id, ImplementRequest req) {
        var e = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (e.getDirectorDecision() == null)
            throw new AppException("No director decision yet", HttpStatus.BAD_REQUEST);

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
        return toDto(saved);
    }
}
