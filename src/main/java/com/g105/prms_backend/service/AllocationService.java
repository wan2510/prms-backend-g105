package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID; // Đảm bảo bạn có Repo này, nếu chưa có hãy tạo interface rỗng tương tự các repo khác
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.dto.allocation.AllocationDto;
import com.g105.prms_backend.dto.allocation.AllocationTimelineDto;
import com.g105.prms_backend.dto.allocation.CreateAllocationRequest;
import com.g105.prms_backend.dto.allocation.ProjectLookupDto;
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

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public List<AllocationDto> getAllocations() {
        LocalDate now = LocalDate.now();
        return assignmentRepo.findAll().stream().map(a -> {
            String status = "ACTIVE";
            
            // FIX: Xóa .toLocalDate() vì bản thân a.getStartDate() đã là LocalDate
            if (a.getStartDate() != null && now.isBefore(a.getStartDate())) {
                status = "UPCOMING";
            // FIX: Xóa .toLocalDate() tại đây luôn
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
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhân sự có ID: " + req.getStaffId()));
        var project = projectRepo.findById(req.getProjectId())
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy dự án có ID: " + req.getProjectId()));

        LocalDate start = LocalDate.parse(req.getStartDate(), FORMATTER);
        LocalDate end = LocalDate.parse(req.getEndDate(), FORMATTER);

        // FIX: Không dùng "ACTIVE" viết hoa toàn bộ hay "UPCOMING" vì làm gãy Check Constraint của DB.
        // Gán chính xác chuỗi "Active" để SQL Server chấp nhận lưu trữ bản ghi.
        String dbStatus = "Active"; 

        com.g105.prms_backend.entity.Assignment assignment = com.g105.prms_backend.entity.Assignment.builder()
            .assignmentId(UUID.randomUUID())
            .staff(staff)
            .project(project)
            .allocationPercent(BigDecimal.valueOf(req.getAllocationPercent()))
            .startDate(start)
            .endDate(end)
            .status(dbStatus)
            .build();

        assignmentRepo.save(assignment);
    }

    @Transactional
    public void updateAllocation(UUID id, CreateAllocationRequest req) {
        var assignment = assignmentRepo.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bản ghi phân bổ có ID: " + id));

        var staff = staffRepo.findById(req.getStaffId())
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhân sự"));
        var project = projectRepo.findById(req.getProjectId())
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy dự án"));

        LocalDate start = LocalDate.parse(req.getStartDate(), FORMATTER);
        LocalDate end = LocalDate.parse(req.getEndDate(), FORMATTER);

        assignment.setStaff(staff);
        assignment.setProject(project);
        assignment.setAllocationPercent(BigDecimal.valueOf(req.getAllocationPercent()));
        assignment.setStartDate(start);
        assignment.setEndDate(end);
        
        // FIX: Đồng bộ chuỗi "Active" khi cập nhật dữ liệu phân bổ phân hệ
        assignment.setStatus("Active"); 

        assignmentRepo.save(assignment);
    }

    @Transactional
    public void deleteAllocation(UUID id) {
        assignmentRepo.deleteById(id);
    }

    // ── Lấy danh sách Dự án đổ vào Dropdown Select trên giao diện ──
    public List<ProjectLookupDto> getProjectLookup() {
        return projectRepo.findAll().stream()
            .map(p -> new ProjectLookupDto(p.getProjectId(), p.getProjectName()))
            .collect(Collectors.toList());
    }
}