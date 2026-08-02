package com.g105.prms_backend.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.hr.HrDashboardDto;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.LeaveRequestRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;

import lombok.RequiredArgsConstructor;


@Service
@RequiredArgsConstructor
public class HrDashboardService {

    private final StaffMemberRepository staffRepo;
    private final SkillUpdateRequestRepository skillRequestRepo;
    private final HiringRequestRepository hiringRepo;
    private final LeaveRequestRepository leaveRepo;

    public HrDashboardDto getDashboard() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (Object[] row : staffRepo.countGroupByStatus()) {
            String status = row[0] != null ? row[0].toString().toUpperCase() : "UNKNOWN";
            byStatus.merge(status, (Long) row[1], Long::sum);
        }

        long total = staffRepo.countActiveRecords();
        // keys were upper-cased above, so legacy "Active" rows merge into "ACTIVE"
        long active = byStatus.getOrDefault(HrStatus.STAFF_ACTIVE, 0L);

        OffsetDateTime monthStart = LocalDate.now().withDayOfMonth(1)
                .atStartOfDay().atOffset(OffsetDateTime.now().getOffset());

        LocalDate today = LocalDate.now();
        long onLeaveToday = leaveRepo.findApprovedInPeriod(today, today).stream()
                .map(l -> l.getStaff().getStaffId())
                .distinct()
                .count();

        long pending = skillRequestRepo.findAllActive().stream()
                .filter(r -> HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_PENDING))
                .count();
        long reviewed = skillRequestRepo.findAllActive().stream()
                .filter(r -> HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_REVIEWED))
                .count();

        return HrDashboardDto.builder()
                .totalStaff(total)
                .activeStaff(active)
                .inactiveStaff(total - active)
                .staffByStatus(byStatus)
                .newStaffThisMonth(staffRepo.countCreatedSince(monthStart))
                .openSkillRequests(skillRequestRepo.countOpen())
                .pendingSkillRequests(pending)
                .reviewedAwaitingHrDecision(reviewed)
                .hiringAwaitingHrAction(hiringRepo.countAwaitingHrAction())
                .staffOnLeaveToday(onLeaveToday)
                .build();
    }
}
