package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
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
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class EscalationService {

    private final EscalationCaseRepository escalationRepo;
    private final ConflictCaseRepository conflictRepo;
    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;

    private StaffMember currentStaff() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED)).getStaff();
    }

    private String escalationStatus(EscalationCase e) {
        if (e.getDirectorDecision() != null) {
            // Check linked conflict: if Closed → CLOSED
            if ("Closed".equals(e.getConflictCase().getStatus())) return "CLOSED";
            return "DECIDED";
        }
        return "PENDING";
    }

    private List<String> projects(UUID staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName()).distinct().collect(Collectors.toList());
    }

    private EscalationDto toDto(EscalationCase e) {
        return EscalationDto.builder()
            .escalationId(e.getEscalationCaseId())
            .conflictCaseId(e.getConflictCase().getConflictCaseId())
            .affectedStaffName(e.getConflictCase().getStaff().getFullName())
            .submittedByName(e.getCreatedByRm().getFullName())
            .involvedProjects(projects(e.getConflictCase().getStaff().getStaffId()))
            .finalAnalysis(e.getRecommendedOption()) // reuse field
            .recommendedOption(e.getRecommendedOption())
            .conflictDescription(e.getConflictCase().getDescription())
            .directorDecision(e.getDirectorDecision())
            .createdAt(e.getCreatedAt())
            .decidedAt(e.getDecisionAt())
            .status(escalationStatus(e))
            .build();
    }

    // Create ──────────────────────────────────────────────
    @Transactional
    public EscalationDto create(CreateEscalationRequest req) {
        var conflict = conflictRepo.findById(req.getConflictCaseId())
            .orElseThrow(() -> new AppException("Conflict case not found", HttpStatus.NOT_FOUND));
        if (escalationRepo.findByConflictCase_ConflictCaseId(req.getConflictCaseId()).isPresent())
            throw new AppException("Escalation already exists for this conflict", HttpStatus.CONFLICT);
        var esc = EscalationCase.builder()
            .escalationCaseId(UUID.randomUUID())
            .conflictCase(conflict)
            .createdByRm(currentStaff())
            .recommendedOption(req.getRecommendedOption() + "\n\nAnalysis: " + req.getFinalAnalysis())
            .build();
        esc.setCreatedAt(OffsetDateTime.now());
        esc.setUpdatedAt(OffsetDateTime.now());
        // Mark conflict as Escalated
        conflict.setStatus("Escalated");
        conflict.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(conflict);
        return toDto(escalationRepo.save(esc));
    }

    // List ────────────────────────────────────────────────
    public List<EscalationDto> list() {
        return escalationRepo.findAllByOrderByCreatedAtDesc().stream()
            .map(this::toDto).collect(Collectors.toList());
    }

    // Detail ──────────────────────────────────────────────
    public EscalationDto detail(UUID id) {
        return toDto(escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND)));
    }

    // Director decision (write-once enforced by DB trigger) ─
    @Transactional
    public EscalationDto recordDecision(UUID id, DirectorDecisionRequest req) {
        var esc = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (esc.getDirectorDecision() != null)
            throw new AppException("Decision already recorded and cannot be changed (GBR-05)", HttpStatus.CONFLICT);
        esc.setDirectorDecision(req.getDecisionText());
        esc.setDecisionAt(OffsetDateTime.now());
        esc.setUpdatedAt(OffsetDateTime.now());
        var saved = escalationRepo.save(esc);

        // GBR-03 + GBR-05: quyết định của Director là write-once, phải được log vĩnh viễn
        auditLogRepo.save(AuditLog.builder()
            .actorUserId(currentStaff().getStaffId())
            .entityType("EscalationCase")
            .entityId(saved.getEscalationCaseId())
            .action("Approve")
            .oldValue(null)
            .newValue("{\"directorDecision\":\"" + req.getDecisionText().replace("\"", "'") + "\"}")
            .build());

        return toDto(saved);
    }

    // Implement ───────────────────────────────────────────
    @Transactional
    public EscalationDto implement(UUID id, ImplementRequest req) {
        var esc = escalationRepo.findById(id)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (esc.getDirectorDecision() == null)
            throw new AppException("No director decision yet", HttpStatus.BAD_REQUEST);
        // Append notes to decision_rationale
        esc.setDecisionRationale(req.getImplementationNotes());
        esc.setUpdatedAt(OffsetDateTime.now());
        // Close both cases
        var conflict = esc.getConflictCase();
        String oldStatus = conflict.getStatus();
        conflict.setStatus("Closed"); conflict.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(conflict);
        var saved = escalationRepo.save(esc);

        // GBR-03: audit trail khi RM implement quyết định của Director
        auditLogRepo.save(AuditLog.builder()
            .actorUserId(currentStaff().getStaffId())
            .entityType("ConflictCase")
            .entityId(conflict.getConflictCaseId())
            .action("Update")
            .oldValue("{\"status\":\"" + oldStatus + "\"}")
            .newValue("{\"status\":\"Closed\",\"implementedFromEscalation\":\"" + saved.getEscalationCaseId() + "\"}")
            .build());

        return toDto(saved);
    }
}