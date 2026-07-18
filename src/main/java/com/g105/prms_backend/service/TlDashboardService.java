package com.g105.prms_backend.service;

import java.util.Set;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.dashboard.TlDashboardDto;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EvaluationScheduleRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * SCR-23 — Team Lead dashboard. Số liệu tính live theo team TL phụ trách,
 * KHÔNG hardcode.
 */
@Service
@RequiredArgsConstructor
public class TlDashboardService {

    private static final Set<String> OPEN_SKILL_REQ = Set.of("PENDING", "SCHEDULED", "REVIEWED");
    private static final Set<String> OPEN_CONFLICT = Set.of("open", "inreview");

    private final StaffMemberRepository staffRepo;
    private final SkillUpdateRequestRepository skillRequestRepo;
    private final EvaluationScheduleRepository evaluationRepo;
    private final ConflictCaseRepository conflictRepo;
    private final CurrentUserService currentUser;

    public TlDashboardDto getDashboard() {
        Integer me = currentUser.getStaff().getStaffId();

        long teamMembers = staffRepo.countByTeamLead(me);

        long openSkillRequests = skillRequestRepo.findByTeamLead(me).stream()
                .filter(r -> r.getStatus() != null && OPEN_SKILL_REQ.contains(r.getStatus().toUpperCase()))
                .count();

        long teamConflicts = conflictRepo.findByTeamLeadStaffId(me).stream()
                .filter(c -> c.getStatus() != null && OPEN_CONFLICT.contains(c.getStatus().toLowerCase()))
                .count();

        long pendingEvaluations = evaluationRepo.findByTeamLead(me).stream()
                .filter(s -> "PENDING".equalsIgnoreCase(s.getStatus()))
                .count();

        return TlDashboardDto.builder()
                .teamMemberCount(teamMembers)
                .openSkillRequestCount(openSkillRequests)
                .teamConflictCount(teamConflicts)
                .pendingEvaluationCount(pendingEvaluations)
                .build();
    }
}
