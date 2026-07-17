package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.allocation.AllocationDto;
import com.g105.prms_backend.model.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.model.dto.allocation.CreateAllocationRequest;
import com.g105.prms_backend.model.dto.allocation.ProjectLookupDto;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AllocationService {

    private final AssignmentRepository assignmentRepo;
    private final StaffMemberRepository staffRepo;
    private final ProjectRepository projectRepo;
    private final ConflictService conflictService;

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

    @Transactional
    public void createAllocation(CreateAllocationRequest req) {
        var staff = staffRepo.findById(req.getStaffId())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự có ID: " + req.getStaffId(),
                        HttpStatus.NOT_FOUND));
        var project = projectRepo.findById(req.getProjectId())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án có ID: " + req.getProjectId(),
                        HttpStatus.NOT_FOUND));

        LocalDate start = LocalDate.parse(req.getStartDate(), FORMATTER);
        LocalDate end = LocalDate.parse(req.getEndDate(), FORMATTER);

        com.g105.prms_backend.model.entity.Assignment assignment = com.g105.prms_backend.model.entity.Assignment
                .builder()
                .staff(staff)
                .project(project)
                .allocationPercent(BigDecimal.valueOf(req.getAllocationPercent()))
                .startDate(start)
                .endDate(end)
                .status("Active")
                .azureSyncStatus("NotRequired")
                .build();

        assignmentRepo.save(assignment);

        conflictService.checkAndCreateConflictCase(req.getStaffId());
    }

    @Transactional
    public void updateAllocation(Long id, CreateAllocationRequest req) {
        var assignment = assignmentRepo.findById(id)
                .orElseThrow(
                        () -> new AppException("Không tìm thấy bản ghi phân bổ có ID: " + id, HttpStatus.NOT_FOUND));

        var staff = staffRepo.findById(req.getStaffId())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
        var project = projectRepo.findById(req.getProjectId())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));

        LocalDate start = LocalDate.parse(req.getStartDate(), FORMATTER);
        LocalDate end = LocalDate.parse(req.getEndDate(), FORMATTER);

        assignment.setStaff(staff);
        assignment.setProject(project);
        assignment.setAllocationPercent(BigDecimal.valueOf(req.getAllocationPercent()));
        assignment.setStartDate(start);
        assignment.setEndDate(end);
        assignment.setStatus("Active");
        assignment.setUpdatedAt(java.time.OffsetDateTime.now());

        assignmentRepo.save(assignment);

        conflictService.checkAndCreateConflictCase(req.getStaffId());
    }

    @Transactional
    public void deleteAllocation(Long id) {
        var assignment = assignmentRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy bản ghi phân bổ có ID: " + id,
                        HttpStatus.NOT_FOUND));
        assignment.setDeleted(true);
        assignment.setStatus("Cancelled");
        assignment.setUpdatedAt(java.time.OffsetDateTime.now());
        assignmentRepo.save(assignment);

        // Re-evaluate over-allocation for the affected staff now that this share is freed.
        conflictService.checkAndCreateConflictCase(assignment.getStaff().getStaffId());
    }

    public List<ProjectLookupDto> getProjectLookup() {
        return projectRepo.findAll().stream()
                .map(p -> new ProjectLookupDto(p.getProjectId(), p.getProjectName()))
                .collect(Collectors.toList());
    }
}
