package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.ResourceInventoryDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResourceInventoryService {

    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;
    private final SkillsetRepository skillsetRepo;
    private final TeamRepository teamRepo;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-DD");

    public PaginatedResourceResponse getResources(String search, String status, String skill, String department, int page, int size) {
        List<StaffMember> allStaff = staffRepo.findAll();

        // Chuyển đổi và tính toán dữ liệu
        List<ResourceInventoryDto> dtos = allStaff.stream().map(staff -> {
            BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
            int allocVal = (alloc != null) ? alloc.intValue() : 0;

            // Xác định trạng thái dựa trên % allocation thực tế
            String calculatedStatus = "available";
            if (allocVal > 100) calculatedStatus = "over";
            else if (allocVal > 0) calculatedStatus = "allocated";
            
            // Giả lập trạng thái nghỉ phép nếu trạng thái nhân sự trong DB là OnLeave
            if ("ON_LEAVE".equalsIgnoreCase(staff.getStatus())) {
                calculatedStatus = "on_leave";
            }

            // Lấy email từ UserAccount liên kết
            String email = userRepo.findAll().stream()
                .filter(u -> u.getStaff() != null && u.getStaff().getStaffId().equals(staff.getStaffId()))
                .map(s -> s.getEmail())
                .findFirst().orElse("");

            // Kỹ năng thật từ quan hệ staff_member_skillset (trước đây hardcode 4 skill giả)
            List<String> realSkills = staff.getSkills().stream()
                .map(s -> s.getName())
                .collect(Collectors.toList());

            return ResourceInventoryDto.builder()
                .id(staff.getStaffId())
                .name(staff.getFullName())
                .email(email)
                .department(staff.getTeam() != null ? staff.getTeam().getTeamName() : "Chưa gán Team")
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : "Chưa xác định")
                .skills(realSkills)
                .allocationPercent(allocVal)
                .status(calculatedStatus)
                .build();
        }).collect(Collectors.toList());

        // Thực hiện lọc (Filter) dữ liệu trên bộ nhớ phù hợp với yêu cầu Frontend
        if (search != null && !search.isBlank()) {
            String lowerSearch = search.toLowerCase();
            dtos = dtos.stream().filter(r -> r.getName().toLowerCase().contains(lowerSearch) || r.getEmail().toLowerCase().contains(lowerSearch)).collect(Collectors.toList());
        }
        if (status != null && !status.isBlank()) {
            dtos = dtos.stream().filter(r -> r.getStatus().equalsIgnoreCase(status)).collect(Collectors.toList());
        }
        if (department != null && !department.isBlank()) {
            dtos = dtos.stream().filter(r -> r.getDepartment().equalsIgnoreCase(department)).collect(Collectors.toList());
        }
        // Lọc theo skill thật (trước đây không lọc được vì skill toàn bộ là dữ liệu giả giống nhau)
        if (skill != null && !skill.isBlank()) {
            dtos = dtos.stream().filter(r -> r.getSkills().stream().anyMatch(s -> s.equalsIgnoreCase(skill))).collect(Collectors.toList());
        }

        int total = dtos.size();
        // Xử lý cắt danh sách phân trang (Pagination)
        int fromIndex = (page - 1) * size;
        if (fromIndex >= total) {
            return PaginatedResourceResponse.builder().content(Collections.emptyList()).totalElements(total).build();
        }
        int toIndex = Math.min(fromIndex + size, total);
        List<ResourceInventoryDto> pagedContent = dtos.subList(fromIndex, toIndex);

        return PaginatedResourceResponse.builder()
                .content(pagedContent)
                .totalElements(total)
                .build();
    }

    public ResourceDetailDto getResourceDetail(Integer id) {
        StaffMember staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));

        BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
        int allocVal = (alloc != null) ? alloc.intValue() : 0;

        String calculatedStatus = allocVal > 100 ? "over" : (allocVal > 0 ? "allocated" : "available");
        
        String email = userRepo.findAll().stream()
                .filter(u -> u.getStaff() != null && u.getStaff().getStaffId().equals(staff.getStaffId()))
                .map(u -> u.getEmail())
                .findFirst().orElse("");

        // Lấy danh sách phân công dự án thực tế hiện tại
        List<ResourceDetailDto.CurrentAssignmentSummary> activeAssigns = assignmentRepo.findActiveByStaff(staff.getStaffId()).stream()
                .map(a -> ResourceDetailDto.CurrentAssignmentSummary.builder()
                        .assignmentId(a.getAssignmentId())
                        .projectName(a.getProject().getProjectName())
                        .startDate(a.getStartDate() != null ? a.getStartDate().format(DATE_FORMATTER) : "")
                        .endDate(a.getEndDate() != null ? a.getEndDate().format(DATE_FORMATTER) : "")
                        .allocationPercent(a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
                        .role("Developer")
                        .build())
                .collect(Collectors.toList());

        List<String> realSkills = staff.getSkills().stream()
            .map(s -> s.getName())
            .collect(Collectors.toList());

        return ResourceDetailDto.builder()
                .id(staff.getStaffId())
                .name(staff.getFullName())
                .email(email)
                .department(staff.getTeam() != null ? staff.getTeam().getTeamName() : "Chưa gán")
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : "Chưa xác định")
                .allocationPercent(allocVal)
                .status(calculatedStatus)
                .skills(realSkills)
                .note(null) // DB không có cột lưu ghi chú nhân sự — trước đây bị hardcode 1 câu giả cho mọi người
                .currentAssignments(activeAssigns)
                .build();
    }

    @Transactional
    public void updateResource(Integer id, UpdateResourceRequest req) {
        StaffMember staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
        
        // Cập nhật thông tin bổ sung (Có thể mở rộng ghi log hoặc lưu vào ResourceProfile)
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);
    }

    public List<String> getSkills() {
        return skillsetRepo.findByActiveTrueOrderByName().stream()
            .map(s -> s.getName())
            .collect(Collectors.toList());
    }

    public List<String> getDepartments() {
        // getResources() phía trên: field department = staff.getTeam().getTeamName())
        return teamRepo.findByDeletedFalseOrderByTeamName().stream()
            .map(t -> t.getTeamName())
            .collect(Collectors.toList());
    }
}