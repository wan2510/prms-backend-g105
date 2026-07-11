package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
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

    public List<AllocationDto> getAllocations() {
        LocalDate now = LocalDate.now();
        return assignmentRepo.findAll().stream().map(a -> {
            String status = "ACTIVE";
            if (a.getStartDate() != null && now.isBefore(a.getStartDate())) {
                status = "UPCOMING";
            } else if (a.getEndDate() != null && now.isAfter(a.getEndDate())) {
                status = "ENDED";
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
                .allocationPercent(a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
                .status(status)
                .build();
        }).collect(Collectors.toList());
    }

    public List<AllocationTimelineDto> getTimeline(String startDate, String endDate) {
        return staffRepo.findAll().stream().map(staff -> {
            BigDecimal totalAlloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
            
            List<AllocationTimelineDto.AssignmentBar> bars = assignmentRepo.findActiveByStaff(staff.getStaffId()).stream()
                .map(a -> AllocationTimelineDto.AssignmentBar.builder()
                    .assignmentId(a.getAssignmentId())
                    .projectId(a.getProject().getProjectId())
                    .projectName(a.getProject().getProjectName())
                    .allocationPercent(a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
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
            .orElseThrow(() -> new AppException("Không tìm thấy nhân sự có ID: " + req.getStaffId(), HttpStatus.NOT_FOUND));
        var project = projectRepo.findById(req.getProjectId())
            .orElseThrow(() -> new AppException("Không tìm thấy dự án có ID: " + req.getProjectId(), HttpStatus.NOT_FOUND));

        LocalDate start = LocalDate.parse(req.getStartDate(), FORMATTER);
        LocalDate end = LocalDate.parse(req.getEndDate(), FORMATTER);

        String dbStatus = "Active"; 

        com.g105.prms_backend.model.entity.Assignment assignment = com.g105.prms_backend.model.entity.Assignment.builder()
            .assignmentId(UUID.randomUUID())
            .staff(staff)
            .project(project)
            .allocationPercent(BigDecimal.valueOf(req.getAllocationPercent()))
            .startDate(start)
            .endDate(end)
            .status(dbStatus)
            .build();

        assignmentRepo.save(assignment);
        
        // Quét tự động kích hoạt tạo conflict case
        conflictService.checkAndCreateConflictCase(req.getStaffId());
    }

    @Transactional
    public void updateAllocation(UUID id, CreateAllocationRequest req) {
        var assignment = assignmentRepo.findById(id)
            .orElseThrow(() -> new AppException("Không tìm thấy bản ghi phân bổ có ID: " + id, HttpStatus.NOT_FOUND));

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

        assignmentRepo.save(assignment);
        
        // Quét tự động cập nhật lại trạng thái quá tải
        conflictService.checkAndCreateConflictCase(req.getStaffId());
    }

    @Transactional
    public void deleteAllocation(UUID id) {
        assignmentRepo.deleteById(id);
    }

    public List<ProjectLookupDto> getProjectLookup() {
        return projectRepo.findAll().stream()
            .map(p -> new ProjectLookupDto(p.getProjectId(), p.getProjectName()))
            .collect(Collectors.toList());
    }
}