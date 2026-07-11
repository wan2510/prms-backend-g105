package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.conflict.AllocationAnalysisDto;
import com.g105.prms_backend.model.dto.conflict.CloseConflictRequest;
import com.g105.prms_backend.model.dto.conflict.ConflictCaseDto;
import com.g105.prms_backend.model.dto.conflict.DashboardStatsDto;
import com.g105.prms_backend.model.dto.conflict.PendingReportDto;
import com.g105.prms_backend.model.dto.conflict.ProposalDto;
import com.g105.prms_backend.model.dto.conflict.ProposeResolutionRequest;
import com.g105.prms_backend.model.dto.conflict.RaiseConflictFlagRequest;
import com.g105.prms_backend.model.dto.conflict.ResourcePoolDto;
import com.g105.prms_backend.model.dto.conflict.RespondProposalRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.ResolutionProposal;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ResolutionProposalRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class ConflictService {

    private final ConflictCaseRepository conflictRepo;
    private final ResolutionProposalRepository proposalRepo;
    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    private final UserAccountRepository userRepo;
    private final AuditLogRepository auditLogRepo;

    //Ngưỡng an toàn allocation, mặc định 80% (đọc từ application.properties)
    @Value("${conflict.over-allocation-threshold:80}")
    private int overAllocationThreshold;

    // ── Helpers ────────────────────────────────────────────────────
    private StaffMember currentStaff() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        var ua = userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
        return ua.getStaff();
    }
    private String currentRole() {
        return SecurityContextHolder.getContext().getAuthentication()
            .getAuthorities().iterator().next().getAuthority().replace("ROLE_","");
    }
    // Map DB status (PascalCase) ↔ frontend status (UPPER_CASE)
    private String toFe(String s) {
        return switch (s) {
            case "Open"      -> "OPEN";
            case "InReview"  -> "IN_REVIEW";
            case "Resolved"  -> "RESOLVED";
            case "Escalated" -> "ESCALATED";
            case "Closed"    -> "CLOSED";
            default          -> s.toUpperCase();
        };
    }
    private String toDb(String s) {
        return switch (s) {
            case "OPEN"      -> "Open";
            case "IN_REVIEW" -> "InReview";
            case "RESOLVED"  -> "Resolved";
            case "ESCALATED" -> "Escalated";
            case "CLOSED"    -> "Closed";
            default          -> s;
        };
    }
    // Map DB optionType ↔ frontend resolutionType
    private String optionToFe(String o) {
        return switch (o) {
            case "Reassign"        -> "SUBSTITUTE_STAFF";
            case "SplitAllocation" -> "REBALANCE_ALLOCATION";
            case "DeferProject"    -> "ADJUST_TIMELINE";
            case "HireExternal"    -> "INITIATE_TRAINING";
            default                -> o.toUpperCase();
        };
    }
    private String feToOption(String f) {
        return switch (f) {
            case "SUBSTITUTE_STAFF"     -> "Reassign";
            case "REBALANCE_ALLOCATION" -> "SplitAllocation";
            case "ADJUST_TIMELINE"      -> "DeferProject";
            case "INITIATE_TRAINING"    -> "HireExternal";
            default                     -> "Other";
        };
    }
    private String proposalStatusFe(String s) {
        return switch (s) {
            case "Pending" -> "PENDING";
            case "Accepted" -> "ACCEPTED";
            case "Rejected" -> "REJECTED";
            case "Superseded" -> "SUPERSEDED";
            default -> s.toUpperCase();
        };
    }
    private String computeSeverity(BigDecimal alloc) {
        if (alloc == null) return "LOW";
        int v = alloc.intValue();
        if (v >= 120) return "HIGH";
        if (v >= 100) return "MEDIUM";
        return "LOW";
    }
    private List<String> involvedProjects(UUID staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName())
            .distinct().collect(Collectors.toList());
    }
    private ConflictCaseDto toDto(ConflictCase c) {
        BigDecimal alloc = assignmentRepo.sumAllocationByStaff(c.getStaff().getStaffId());
        List<ProposalDto> proposals = proposalRepo
            .findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(c.getConflictCaseId())
            .stream().map(p -> ProposalDto.builder()
                .proposalId(p.getProposalId())
                .resolutionType(optionToFe(p.getOptionType()))
                .description(p.getDescription())
                .status(proposalStatusFe(p.getResponseStatus()))
                .proposedAt(p.getCreatedAt())
                .counterComment(null) 
                .build()).collect(Collectors.toList());
        return ConflictCaseDto.builder()
            .caseId(c.getConflictCaseId())
            .affectedStaffName(c.getStaff().getFullName())
            .affectedStaffId(c.getStaff().getStaffId())
            .conflictType(c.getConflictType().equals("OverAllocation") ? "OVER_ALLOCATION" : c.getConflictType().toUpperCase())
            .involvedProjects(involvedProjects(c.getStaff().getStaffId()))
            .severity(computeSeverity(alloc))
            .status(toFe(c.getStatus()))
            .detectedAt(c.getDetectedAt())
            .rmAnalysis(c.getDescription())
            .currentAllocationPercent(alloc)
            .proposals(proposals)
            .build();
    }

    // ── List ────────────────────────────────────────────────
    public List<ConflictCaseDto> list(String status) {
        String role = currentRole();
        List<ConflictCase> cases;
        if ("RESOURCE_MANAGER".equals(role)) {
            cases = status != null && !status.isBlank()
                ? conflictRepo.findByStatusOrderByDetectedAtDesc(toDb(status))
                : conflictRepo.findAllByOrderByDetectedAtDesc();
        } else if ("PROJECT_MANAGER".equals(role)) {
            cases = conflictRepo.findByPmStaffId(currentStaff().getStaffId());
        } else if ("TEAM_LEAD".equals(role)) {
            cases = conflictRepo.findByTeamLeadStaffId(currentStaff().getStaffId());
        } else {
            cases = Collections.emptyList();
        }
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    // ── Detail ──────────────────────────────────────────────
    public ConflictCaseDto detail(UUID caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Conflict case not found", HttpStatus.NOT_FOUND));
        String role = currentRole();
        if ("PROJECT_MANAGER".equals(role)) {
            boolean related = assignmentRepo.findActiveByStaff(c.getStaff().getStaffId())
                .stream().anyMatch(a -> a.getProject().getOwnerPm().getStaffId()
                    .equals(currentStaff().getStaffId()));
            if (!related) throw new AppException("Access denied", HttpStatus.FORBIDDEN);
        }
        return toDto(c);
    }

    // ── Analyse OPEN→IN_REVIEW ─────────────────────────────
    @Transactional
    public void analyse(UUID caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"Open".equals(c.getStatus()))
            throw new AppException("Case is not OPEN", HttpStatus.BAD_REQUEST);
        c.setStatus("InReview");
        c.setUpdatedAt(OffsetDateTime.now());
        c.setUpdatedBy(currentStaff().getStaffId());
        conflictRepo.save(c);
    }

    // ── Allocation analysis ─────────────────────────────────
    public AllocationAnalysisDto analysis(UUID staffId) {
        BigDecimal total = assignmentRepo.sumAllocationByStaff(staffId);
        List<AllocationAnalysisDto.AssignmentSummary> sums =
            assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> AllocationAnalysisDto.AssignmentSummary.builder()
                .assignmentId(a.getAssignmentId())
                .projectName(a.getProject().getProjectName())
                .startDate(a.getStartDate()).endDate(a.getEndDate())
                .allocationPercent(a.getAllocationPercent())
                .status(a.getStatus())
                .build()).collect(Collectors.toList());
        return AllocationAnalysisDto.builder().totalAllocation(total).assignments(sums).build();
    }

    // ── Propose resolution ──────────────────────────────────
    @Transactional
    public void propose(UUID caseId, ProposeResolutionRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"InReview".equals(c.getStatus()))
            throw new AppException("Case must be IN_REVIEW to propose", HttpStatus.BAD_REQUEST);
        // Supersede pending proposals
        proposalRepo.findByConflictCase_ConflictCaseIdAndResponseStatus(caseId, "Pending")
            .forEach(p -> { p.setResponseStatus("Superseded"); proposalRepo.save(p); });
        var proposal = ResolutionProposal.builder()
            .proposalId(UUID.randomUUID())
            .conflictCase(c)
            .proposedBy(currentStaff())
            .optionType(feToOption(req.getResolutionType()))
            .description(req.getDescription())
            .responseStatus("Pending")
            .build();
        proposalRepo.save(proposal);
    }

    // ── Respond ─────────────────────────────────────────────
    @Transactional
    public void respond(UUID caseId, UUID proposalId, RespondProposalRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if ("Escalated".equals(c.getStatus()))
            throw new AppException("Case has been escalated, responses are locked", HttpStatus.CONFLICT);
        var p = proposalRepo.findById(proposalId)
            .orElseThrow(() -> new AppException("Proposal not found", HttpStatus.NOT_FOUND));
        if (!"Pending".equals(p.getResponseStatus()))
            throw new AppException("Proposal is no longer pending", HttpStatus.BAD_REQUEST);
        if ("ACCEPT".equals(req.getAction())) {
            p.setResponseStatus("Accepted");
        } else {
            p.setResponseStatus("Rejected");
            p.setDescription(p.getDescription() + "\n[Counter]: " + req.getCounterComment());
        }
        p.setRespondedAt(OffsetDateTime.now());
        p.setRespondedBy(currentStaff().getStaffId());
        proposalRepo.save(p);
    }

    // ── Close ───────────────────────────────────────────────
    @Transactional
    public void close(UUID caseId, CloseConflictRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"RESOLVE".equals(req.getAction()) && !"ESCALATE".equals(req.getAction()))
            throw new AppException("Invalid action", HttpStatus.BAD_REQUEST);
        String oldStatus = c.getStatus();
        String auditAction;
        if ("RESOLVE".equals(req.getAction())) {
            boolean hasPending = !proposalRepo
                .findByConflictCase_ConflictCaseIdAndResponseStatus(caseId, "Pending").isEmpty();
            if (hasPending && !req.isForce())
                throw new AppException("Not all parties have accepted the proposal", HttpStatus.CONFLICT);
            c.setStatus("Resolved");
            auditAction = "Update";
        } else {
            c.setStatus("Escalated");
            auditAction = "Escalate";
        }
        c.setUpdatedAt(OffsetDateTime.now());
        c.setUpdatedBy(currentStaff().getStaffId());
        conflictRepo.save(c);

        // GBR-03: mọi thay đổi liên quan conflict resolution phải được log vĩnh viễn
        auditLogRepo.save(AuditLog.builder()
            .actorUserId(currentStaff().getStaffId())
            .entityType("ConflictCase")
            .entityId(c.getConflictCaseId())
            .action(auditAction)
            .oldValue("{\"status\":\"" + oldStatus + "\"}")
            .newValue("{\"status\":\"" + c.getStatus() + "\",\"force\":" + req.isForce() + "}")
            .build());
    }

    public DashboardStatsDto getDashboardStats() {
        var allStaff = staffRepo.findAll();
        long available = 0;
        long allocated = 0;
        long over = 0;
        double sumUtilization = 0;
        int countWithAlloc = 0;

        for (var staff : allStaff) {
            java.math.BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
            int allocVal = (alloc != null) ? alloc.intValue() : 0;
            
            sumUtilization += allocVal;
            if (allocVal > 0) countWithAlloc++;

            if (allocVal == 0) {
                available++;
            } else if (allocVal <= 100) {
                allocated++;
            } else {
                over++;
            }
        }

        double totalUtilizationAvg = countWithAlloc > 0 ? (sumUtilization / allStaff.size()) : 0.0;

        return DashboardStatsDto.builder()
            .availableCount(available)
            .allocatedCount(allocated)
            .overCount(over)
            .pendingReportsCount(3) 
            .totalUtilization(Math.min(totalUtilizationAvg, 100.0))
            .build();
    }

    public List<ResourcePoolDto> getDashboardResourcePool() {
        return staffRepo.findAll().stream().map(staff -> {
            java.math.BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
            int allocVal = (alloc != null) ? alloc.intValue() : 0;
            
            String status = "available";
            if (allocVal > 100) status = "over";
            else if (allocVal > 0) status = "allocated";

            List<String> projs = involvedProjects(staff.getStaffId());
            String activeProj = projs.isEmpty() ? "—" : projs.get(0);

            return ResourcePoolDto.builder()
                .id(staff.getStaffId())
                .name(staff.getFullName())
                .role(staff.getTeam() != null ? "Developer" : "Chuyên viên")
                .level("Middle") 
                .project(activeProj)
                .status(status)
                .build();
        }).limit(10).collect(Collectors.toList()); 
    }

    public List<ConflictCaseDto> getDashboardRecentConflicts() {
        return conflictRepo.findAllByOrderByDetectedAtDesc().stream()
            .filter(c -> "Open".equals(c.getStatus()) || "InReview".equals(c.getStatus()))
            .map(this::toDto)
            .limit(5)
            .collect(Collectors.toList());
    }

    public List<PendingReportDto> getDashboardPendingReports() {
        return List.of(
            PendingReportDto.builder()
                .id(UUID.randomUUID())
                .team("Team Alpha")
                .type("Tiến độ Tuần")
                .submitted("Hôm nay, 14:30")
                .build(),
            PendingReportDto.builder()
                .id(UUID.randomUUID())
                .team("Team Beta")
                .type("Yêu cầu nhân sự")
                .submitted("Hôm qua, 09:15")
                .build()
        );
    }

    @Transactional
    public void checkAndCreateConflictCase(UUID staffId) {
        BigDecimal total = assignmentRepo.sumAllocationByStaff(staffId);
        int totalVal = (total != null) ? total.intValue() : 0;
        
        if (totalVal > overAllocationThreshold) {
            boolean exists = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
                .anyMatch(c -> c.getStaff().getStaffId().equals(staffId) 
                    && ("Open".equalsIgnoreCase(c.getStatus()) || "InReview".equalsIgnoreCase(c.getStatus())));
                    
            if (!exists) {
                var staff = staffRepo.findById(staffId)
                    .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
                    
                // FIX: Loại bỏ hoàn toàn phương thức .deleted(false) / .isDeleted(0) gãy chuỗi Builder
                ConflictCase newCase = ConflictCase.builder()
                    .conflictCaseId(UUID.randomUUID())
                    .staff(staff)
                    .conflictType("OverAllocation")
                    .status("Open")
                    .description("Hệ thống tự động phát hiện nhân sự " + staff.getFullName() + " bị over-allocated với tổng hiệu suất đạt " + totalVal + "%.")
                    .detectedAt(OffsetDateTime.now())
                    .createdAt(OffsetDateTime.now())
                    .build();
                    
                conflictRepo.save(newCase);
            }
        }
    }

    // Staff tự báo cáo (raise flag) conflict của chính mình ──
    private static final java.util.Set<String> VALID_CONFLICT_TYPES = java.util.Set.of(
        "OverAllocation", "ScheduleOverlap", "SkillMismatch", "LeaveConflict", "Other");

    @Transactional
    public ConflictCaseDto raiseFlag(RaiseConflictFlagRequest req) {
        StaffMember staff = currentStaff();
        String type = VALID_CONFLICT_TYPES.contains(req.getConflictType()) ? req.getConflictType() : "Other";

        ConflictCase newCase = ConflictCase.builder()
            .staff(staff)
            .conflictType(type)
            .status("Open")
            .description("[Staff tự báo cáo] " + req.getDescription())
            .createdBy(staff.getStaffId())
            .build();
        // @PrePersist trong ConflictCase entity tự sinh id + timestamp, không cần set tay
        var saved = conflictRepo.save(newCase);

        // audit trail cho hành động tạo case mới
        auditLogRepo.save(AuditLog.builder()
            .actorUserId(staff.getStaffId())
            .entityType("ConflictCase")
            .entityId(saved.getConflictCaseId())
            .action("Create")
            .oldValue(null)
            .newValue("{\"source\":\"StaffRaisedFlag\",\"conflictType\":\"" + type + "\"}")
            .build());

        return toDto(saved);
    }
}