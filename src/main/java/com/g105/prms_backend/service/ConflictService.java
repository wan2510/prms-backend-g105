package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;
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
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.ReportRepository;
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
    private final ReportRepository reportRepo;
    private final HiringRequestRepository hiringRequestRepo;

    @Value("${conflict.over-allocation-threshold:80}")
    private int overAllocationThreshold;

    private static final Set<String> VALID_CONFLICT_TYPES = Set.of(
        "OverAllocation", "ScheduleOverlap", "SkillMismatch", "LeaveConflict", "Other");

    private UserAccount currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
            .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
    }

    private StaffMember currentStaff() {
        return currentAccount().getStaff();
    }

    private String currentRole() {
        return SecurityContextHolder.getContext().getAuthentication()
            .getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
    }

    private List<String> involvedProjects(Integer staffId) {
        return assignmentRepo.findActiveByStaff(staffId).stream()
            .map(a -> a.getProject().getProjectName())
            .distinct().collect(Collectors.toList());
    }

    private void audit(String action, ConflictCase c, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
            .actorAccount(currentAccount())
            .entityType("ConflictCase")
            .entityId(String.valueOf(c.getConflictCaseId()))
            .action(action)
            .oldValue(oldValue)
            .newValue(newValue)
            .build());
    }

    private ProposalDto toProposalDto(ResolutionProposal p) {
        return ProposalDto.builder()
            .proposalId(p.getProposalId())
            .optionType(p.getOptionType())
            .description(p.getDescription())
            .proposedByName(p.getProposedBy().getFullName())
            .responseStatus(p.getResponseStatus())
            .respondedByName(p.getRespondedBy() != null ? p.getRespondedBy().getFullName() : null)
            .respondedAt(p.getRespondedAt())
            .createdAt(p.getCreatedAt())
            .build();
    }

    private ConflictCaseDto toDto(ConflictCase c) {
        BigDecimal alloc = assignmentRepo.sumAllocationByStaff(c.getStaff().getStaffId());
        List<ProposalDto> proposals = proposalRepo
            .findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(c.getConflictCaseId())
            .stream().map(this::toProposalDto).collect(Collectors.toList());
        return ConflictCaseDto.builder()
            .caseId(c.getConflictCaseId())
            .affectedStaffName(c.getStaff().getFullName())
            .affectedStaffId(c.getStaff().getStaffId())
            .conflictType(c.getConflictType())
            .involvedProjects(involvedProjects(c.getStaff().getStaffId()))
            .status(c.getStatus())
            .detectedAt(c.getDetectedAt())
            .rmAnalysis(c.getRmAnalysis())
            .currentAllocationPercent(alloc)
            .proposals(proposals)
            .build();
    }

    public List<ConflictCaseDto> list(String status) {
        String role = currentRole();
        List<ConflictCase> cases;
        if ("RESOURCE_MANAGER".equals(role)) {
            cases = status != null && !status.isBlank()
                ? conflictRepo.findByStatusOrderByDetectedAtDesc(status)
                : conflictRepo.findAllByOrderByDetectedAtDesc();
        } else if ("PROJECT_MANAGER".equals(role)) {
            cases = conflictRepo.findByPmStaffId(currentStaff().getStaffId());
        } else if ("TEAM_LEAD".equals(role)) {
            cases = conflictRepo.findByTeamLeadStaffId(currentStaff().getStaffId());
        } else if ("DIRECTOR".equals(role) || "HR".equals(role)) {
            cases = status != null && !status.isBlank()
                ? conflictRepo.findByStatusOrderByDetectedAtDesc(status)
                : conflictRepo.findAllByOrderByDetectedAtDesc();
        } else {
            cases = Collections.emptyList();
        }
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    public ConflictCaseDto detail(Long caseId) {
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

    @Transactional
    public void analyse(Long caseId) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"Open".equals(c.getStatus()))
            throw new AppException("Case is not Open", HttpStatus.BAD_REQUEST);
        c.setStatus("InReview");
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);
    }

    public AllocationAnalysisDto analysis(Integer staffId) {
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

    @Transactional
    public void propose(Long caseId, ProposeResolutionRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"InReview".equals(c.getStatus()))
            throw new AppException("Case must be InReview to propose a resolution", HttpStatus.BAD_REQUEST);

        ResolutionProposal p = ResolutionProposal.builder()
            .conflictCase(c)
            .proposedBy(currentStaff())
            .optionType(req.getOptionType())
            .description(req.getDescription())
            .responseStatus("Pending")
            .build();
        proposalRepo.save(p);
    }

    @Transactional
    public void respond(Long caseId, Long proposalId, RespondProposalRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (Set.of("Escalated", "Closed").contains(c.getStatus()))
            throw new AppException("Case has been escalated/closed, responses are locked", HttpStatus.CONFLICT);

        var p = proposalRepo.findById(proposalId)
            .orElseThrow(() -> new AppException("Proposal not found", HttpStatus.NOT_FOUND));

        p.setResponseStatus("Accept".equalsIgnoreCase(req.getAction()) ? "Accepted" : "Rejected");
        p.setRespondedBy(currentStaff());
        p.setRespondedAt(OffsetDateTime.now());
        if (req.getCounterComment() != null && !req.getCounterComment().isBlank()) {
            p.setDescription(p.getDescription() + "\n[Phản hồi] " + req.getCounterComment());
        }
        proposalRepo.save(p);
    }

    @Transactional
    public void close(Long caseId, CloseConflictRequest req) {
        var c = conflictRepo.findById(caseId)
            .orElseThrow(() -> new AppException("Not found", HttpStatus.NOT_FOUND));
        if (!"RESOLVE".equalsIgnoreCase(req.getAction()) && !"ESCALATE".equalsIgnoreCase(req.getAction()))
            throw new AppException("Invalid action", HttpStatus.BAD_REQUEST);

        String oldStatus = c.getStatus();
        String auditAction;
        if ("RESOLVE".equalsIgnoreCase(req.getAction())) {
            boolean hasPending = proposalRepo.findByConflictCase_ConflictCaseIdOrderByCreatedAtAsc(caseId)
                .stream().anyMatch(p -> "Pending".equals(p.getResponseStatus()));
            if (hasPending && !req.isForce())
                throw new AppException("Còn đề xuất chưa được phản hồi", HttpStatus.CONFLICT);
            c.setStatus("Resolved");
            auditAction = "UPDATE";
        } else {
            c.setStatus("Escalated");
            auditAction = "ESCALATE";
        }
        c.setUpdatedAt(OffsetDateTime.now());
        conflictRepo.save(c);

        audit(auditAction, c,
            "{\"status\":\"" + oldStatus + "\"}",
            "{\"status\":\"" + c.getStatus() + "\",\"force\":" + req.isForce() + "}");
    }

    public DashboardStatsDto getDashboardStats() {
        var allStaff = staffRepo.findAll();
        long available = 0;
        long allocated = 0;
        long over = 0;
        double sumUtilization = 0;
        int countWithAlloc = 0;

        for (var staff : allStaff) {
            BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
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

        // GIAI ĐOẠN 4 — số liệu thật thay cho hardcode:
        long pendingReports = reportRepo.findAllByOrderByCreatedAtDesc().stream()
            .filter(r -> "PENDING".equalsIgnoreCase(r.getStatus()))
            .count();
        long pendingRequests = hiringRequestRepo
            .findByStatusIgnoreCaseOrderByCreatedAtDesc("PENDING").size();
        long hiringWaiting = hiringRequestRepo.countAwaitingHrAction();
        long activePlans = assignmentRepo.findAll().stream()
            .filter(a -> !a.isDeleted() && a.getStatus() != null
                && ("Active".equalsIgnoreCase(a.getStatus()) || "Confirmed".equalsIgnoreCase(a.getStatus())))
            .count();

        return DashboardStatsDto.builder()
            .availableCount(available)
            .allocatedCount(allocated)
            .overCount(over)
            .pendingReportsCount(pendingReports)
            .totalUtilization(Math.min(totalUtilizationAvg, 100.0))
            .pendingRequestsCount(pendingRequests)
            .activeAllocationPlansCount(activePlans)
            .hiringWaitingCount(hiringWaiting)
            .build();
    }

    public List<ResourcePoolDto> getDashboardResourcePool() {
        return staffRepo.findAll().stream().map(staff -> {
            BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
            int allocVal = (alloc != null) ? alloc.intValue() : 0;

            String status = "available";
            if (allocVal > 100) status = "over";
            else if (allocVal > 0) status = "allocated";

            List<String> projs = involvedProjects(staff.getStaffId());
            String activeProj = projs.isEmpty() ? "—" : projs.get(0);

            return ResourcePoolDto.builder()
                .id(staff.getStaffId().longValue())
                .name(staff.getFullName())
                .role(staff.getJobPosition() != null ? staff.getJobPosition().getName() : "—")
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : "—")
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
        // GIAI ĐOẠN 4 — báo cáo PENDING thật từ DB thay cho dữ liệu giả.
        return reportRepo.findAllByOrderByCreatedAtDesc().stream()
            .filter(r -> "PENDING".equalsIgnoreCase(r.getStatus()))
            .limit(5)
            .map(r -> PendingReportDto.builder()
                .id(r.getReportId())
                .team(r.getProject() != null ? r.getProject().getProjectName()
                        : (r.getSenderStaff() != null ? r.getSenderStaff().getFullName() : "—"))
                .type(r.getReportType() != null ? r.getReportType().getName() : "—")
                .submitted(r.getCreatedAt() != null ? r.getCreatedAt().toString() : "")
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public void checkAndCreateConflictCase(Integer staffId) {
        BigDecimal total = assignmentRepo.sumAllocationByStaff(staffId);
        int totalVal = (total != null) ? total.intValue() : 0;

        if (totalVal > overAllocationThreshold) {
            boolean exists = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
                .anyMatch(c -> c.getStaff().getStaffId().equals(staffId)
                    && Set.of("Open", "InReview").contains(c.getStatus()));

            if (!exists) {
                var staff = staffRepo.findById(staffId)
                    .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));

                ConflictCase newCase = ConflictCase.builder()
                    .staff(staff)
                    .conflictType("OverAllocation")
                    .status("Open")
                    .description("Hệ thống tự động phát hiện nhân sự " + staff.getFullName()
                        + " bị over-allocated với tổng hiệu suất đạt " + totalVal + "%.")
                    .build();

                conflictRepo.save(newCase);
            }
        }
    }

    @Transactional
    public ConflictCaseDto raiseFlag(RaiseConflictFlagRequest req) {
        StaffMember staff = currentStaff();
        String type = VALID_CONFLICT_TYPES.contains(req.getConflictType()) ? req.getConflictType() : "Other";

        ConflictCase newCase = ConflictCase.builder()
            .staff(staff)
            .conflictType(type)
            .status("Open")
            .description("[Staff tự báo cáo] " + req.getDescription())
            .build();
        var saved = conflictRepo.save(newCase);

        audit("CREATE", saved, null, "{\"source\":\"StaffRaisedFlag\",\"conflictType\":\"" + type + "\"}");

        return toDto(saved);
    }
}
