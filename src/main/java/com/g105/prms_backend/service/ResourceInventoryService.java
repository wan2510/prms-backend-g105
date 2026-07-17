package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.ResourceInventoryDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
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
    private final JobPositionRepository jobPositionRepo;
    private final SkillsetRepository skillsetRepo;
    private final TeamRepository teamRepo;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public PaginatedResourceResponse getResources(String search, String status, String skill,
                                                   String department, String position, int page, int size) {
        List<StaffMember> allStaff = staffRepo.findAll();

        List<ResourceInventoryDto> dtos = allStaff.stream()
                .filter(s -> !s.isDeleted())
                .map(this::toInventoryDto)
                .collect(Collectors.toList());

        if (search != null && !search.isBlank()) {
            String lowerSearch = search.toLowerCase();
            dtos = dtos.stream()
                    .filter(r -> r.getName().toLowerCase().contains(lowerSearch)
                            || r.getEmail().toLowerCase().contains(lowerSearch))
                    .collect(Collectors.toList());
        }
        if (status != null && !status.isBlank()) {
            dtos = dtos.stream().filter(r -> r.getStatus().equalsIgnoreCase(status)).collect(Collectors.toList());
        }
        if (department != null && !department.isBlank()) {
            dtos = dtos.stream()
                    .filter(r -> r.getDepartment() != null && r.getDepartment().equalsIgnoreCase(department))
                    .collect(Collectors.toList());
        }
        if (position != null && !position.isBlank()) {
            dtos = dtos.stream()
                    .filter(r -> r.getPosition() != null && r.getPosition().equalsIgnoreCase(position))
                    .collect(Collectors.toList());
        }
        if (skill != null && !skill.isBlank()) {
            dtos = dtos.stream()
                    .filter(r -> r.getSkills() != null
                            && r.getSkills().stream().anyMatch(s -> s.equalsIgnoreCase(skill)))
                    .collect(Collectors.toList());
        }

        int total = dtos.size();
        int fromIndex = (page - 1) * size;
        if (fromIndex >= total || fromIndex < 0) {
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

        int allocVal = allocationOf(staff);
        String calculatedStatus = calculateStatus(staff, allocVal);

        List<ResourceDetailDto.CurrentAssignmentSummary> activeAssigns = assignmentRepo
                .findActiveByStaff(staff.getStaffId()).stream()
                .map(a -> ResourceDetailDto.CurrentAssignmentSummary.builder()
                        .assignmentId(a.getAssignmentId())
                        .projectName(a.getProject().getProjectName())
                        .startDate(a.getStartDate() != null ? a.getStartDate().format(DATE_FORMATTER) : "")
                        .endDate(a.getEndDate() != null ? a.getEndDate().format(DATE_FORMATTER) : "")
                        .allocationPercent(a.getAllocationPercent() != null ? a.getAllocationPercent().intValue() : 0)
                        .role(staff.getJobPosition() != null ? staff.getJobPosition().getName() : "—")
                        .build())
                .collect(Collectors.toList());

        return ResourceDetailDto.builder()
                .id(staff.getStaffId())
                .name(staff.getFullName())
                .email(emailOf(staff))
                .department(departmentOf(staff))
                .position(staff.getJobPosition() != null ? staff.getJobPosition().getName() : null)
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : null)
                .allocationPercent(allocVal)
                .status(calculatedStatus)
                .skills(skillsOf(staff))
                .note(null) // RM không sửa/nhập ghi chú hồ sơ — hiển thị trống, khác với HR quản lý hồ sơ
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

    /** Danh sách kỹ năng thật từ dictionary (dùng cho filter Skill) */
    public List<String> getSkills() {
        return skillsetRepo.findByActiveTrueOrderByName().stream()
                .map(skillset -> skillset != null ? skillset.getName() : null)
                .collect(Collectors.toList());
    }

    /** Danh sách team thật (dùng cho filter Team) */
    public List<String> getDepartments() {
        return teamRepo.findByDeletedFalseOrderByTeamName().stream()
                .filter(team -> team != null)
                .map(team -> team.getTeamName())
                .collect(Collectors.toList());
    }

    /** Danh sách vị trí (position) thật từ dictionary (dùng cho filter Position) */
    public List<String> getPositions() {
        return jobPositionRepo.findByActiveTrueOrderByName().stream()
                .filter(Objects::nonNull)
                .map(jp -> jp.getName())
                .collect(Collectors.toList());
    }

    // ── helpers ──────────────────────────────────────────────────────

    private ResourceInventoryDto toInventoryDto(StaffMember staff) {
        int allocVal = allocationOf(staff);
        return ResourceInventoryDto.builder()
                .id(staff.getStaffId())
                .name(staff.getFullName())
                .email(emailOf(staff))
                .department(departmentOf(staff))
                .position(staff.getJobPosition() != null ? staff.getJobPosition().getName() : null)
                .level(staff.getJobLevel() != null ? staff.getJobLevel().getName() : null)
                .skills(skillsOf(staff))
                .allocationPercent(allocVal)
                .currentProject(currentProjectOf(staff))
                .status(calculateStatus(staff, allocVal))
                .build();
    }

    private int allocationOf(StaffMember staff) {
        BigDecimal alloc = assignmentRepo.sumAllocationByStaff(staff.getStaffId());
        return alloc != null ? alloc.intValue() : 0;
    }

    private String calculateStatus(StaffMember staff, int allocVal) {
        if ("ON_LEAVE".equalsIgnoreCase(staff.getStatus())) return "on_leave";
        if (allocVal > 100) return "over";
        if (allocVal > 0) return "allocated";
        return "available";
    }

    private String departmentOf(StaffMember staff) {
        if (staff.getTeam() != null) return staff.getTeam().getTeamName();
        return staff.getDepartment();
    }

    private List<String> skillsOf(StaffMember staff) {
        if (staff.getSkills() == null || staff.getSkills().isEmpty()) return List.of();
        return staff.getSkills().stream()
            .filter(Objects::nonNull)
            .map(s -> s.getName())
            .collect(Collectors.toList());
    }

    private String currentProjectOf(StaffMember staff) {
        List<Assignment> active = assignmentRepo.findActiveByStaff(staff.getStaffId());
        if (active.isEmpty()) return null;
        return active.get(0).getProject().getProjectName();
    }

    private String emailOf(StaffMember staff) {
        return userRepo.findAll().stream()
                .filter(u -> u != null && u.getStaff() != null && u.getStaff().getStaffId().equals(staff.getStaffId()))
                .map(u -> u.getEmail())
                .findFirst().orElse("");
    }
}
