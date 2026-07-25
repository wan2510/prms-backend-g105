package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.dto.allocation.AllocationDto;
import com.g105.prms_backend.model.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * Read-only service phục vụ RM (SCR-13 Staff Work List / SCR-17 Staff Profile).
 * RM chỉ XEM allocation/workload toàn tổ chức; việc tạo/sửa/xoá allocation đã
 * được gỡ bỏ và chỉ sinh qua luồng PM → TL (SCR-47/48 – AllocationRequest).
 */
@Service
@RequiredArgsConstructor
public class AllocationService {

    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    private final ProjectRepository projectRepo;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public List<AllocationDto> getAllocations(Long projectId, String search) {
        LocalDate now = LocalDate.now();
        String needle = (search != null && !search.isBlank()) ? search.trim().toLowerCase() : null;
        return assignmentRepo.findAll().stream()
                .filter(a -> !a.isDeleted())
                .filter(a -> projectId == null || projectId.equals(a.getProject().getProjectId()))
                .filter(a -> {
                    if (needle == null) return true;
                    String staffName = a.getStaff().getFullName() != null ? a.getStaff().getFullName().toLowerCase() : "";
                    String projName = a.getProject().getProjectName() != null ? a.getProject().getProjectName().toLowerCase() : "";
                    return staffName.contains(needle) || projName.contains(needle);
                })
                .map(a -> {
                    String computedStatus = "ACTIVE";
                    if (a.getStartDate() != null && now.isBefore(a.getStartDate())) {
                        computedStatus = "UPCOMING";
                    } else if (a.getEndDate() != null && now.isAfter(a.getEndDate())) {
                        computedStatus = "ENDED";
                    }

                    return AllocationDto.builder()
                            .assignmentId(a.getAssignmentId())
                            .staffId(a.getStaff().getStaffId())
                            .staffName(a.getStaff().getFullName())
                            .projectId(a.getProject().getProjectId())
                            .projectName(a.getProject().getProjectName())
                            .role(a.getProject().getProjectName() != null ? "Developer" : "Member")
                            .startDate(a.getStartDate() != null ? a.getStartDate().format(FORMATTER) : "")
                            .endDate(a.getEndDate() != null ? a.getEndDate().format(FORMATTER) : "")
                            .allocationPercent(
                                    a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
                            .status(computedStatus)
                            .build();
                })
                .collect(Collectors.toList());
    }

    public List<AllocationTimelineDto> getTimeline(String startDate, String endDate) {
        return staffRepo.findAll().stream().map(staff -> {
            BigDecimal totalAlloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());

            List<AllocationTimelineDto.AssignmentBar> bars = assignmentRepo.findActiveByStaff(staff.getStaffId())
                    .stream()
                    .map(a -> AllocationTimelineDto.AssignmentBar.builder()
                            .assignmentId(a.getAssignmentId())
                            .projectId(a.getProject().getProjectId())
                            .projectName(a.getProject().getProjectName())
                            .allocationPercent(
                                    a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
                            .startDate(a.getStartDate() != null ? a.getStartDate().format(FORMATTER) : "")
                            .endDate(a.getEndDate() != null ? a.getEndDate().format(FORMATTER) : "")
                            .build())
                    .collect(Collectors.toList());

            return AllocationTimelineDto.builder()
                    .staffId(staff.getStaffId())
                    .staffName(staff.getFullName())
                    .totalUtilization(totalAlloc != null ? totalAlloc.intValue() : 0)
                    .assignments(bars)
                    .build();
        }).collect(Collectors.toList());
    }

    public List<ProjectLookupDto> getProjectLookup() {
        return projectRepo.findAll().stream()
                .map(p -> new ProjectLookupDto(p.getProjectId(), p.getProjectName()))
                .collect(Collectors.toList());
    }
}
