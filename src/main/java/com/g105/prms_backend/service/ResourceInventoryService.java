package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.resource.PaginatedResourceResponse;
import com.g105.prms_backend.model.dto.resource.ResourceDetailDto;
import com.g105.prms_backend.model.dto.resource.ResourceInventoryDto;
import com.g105.prms_backend.model.dto.resource.UpdateResourceRequest;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/**
 * Kho nguồn lực: danh sách và chi tiết mức tải của nhân sự.
 *
 * <p>Trường {@code allocationPercent} trong {@code ResourceInventoryDto} và
 * {@code ResourceDetailDto} giữ nguyên TÊN (frontend đang đọc) nhưng nay mang
 * nghĩa <b>đỉnh tải theo ngày</b> (peak daily utilization) do
 * {@link EffortCalculationService} tính, thay cho cách cộng dồn phần trăm
 * allocation của mọi assignment bất kể ngày tháng như trước.
 */
@Service
@RequiredArgsConstructor
public class ResourceInventoryService {

    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final UserAccountRepository userRepo;
    private final SkillsetRepository skillsetRepo;
    private final TeamRepository teamRepo;
    private final EffortCalculationService effortCalc;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-DD");

    public PaginatedResourceResponse getResources(String search, String status, String skill, String department, int page, int size) {
        List<Staff> allStaff = staffRepo.findAll();

        // Đỉnh tải (peak daily utilization) của TOÀN BỘ danh sách trong một lượt gọi —
        // trước đây mỗi nhân sự một truy vấn cộng dồn allocation (N+1).
        LocalDate today = LocalDate.now();
        Map<Integer, BigDecimal> peaks = effortCalc.peakUtilizationOf(
                allStaff.stream().map(Staff::getStaffId).collect(Collectors.toList()),
                today,
                today.plusDays(EffortCalculationService.DEFAULT_HORIZON_DAYS));

        // Chuyển đổi và tính toán dữ liệu
        List<ResourceInventoryDto> dtos = allStaff.stream().map(staff -> {
            BigDecimal peak = peaks.get(staff.getStaffId());

            // Xác định trạng thái dựa trên đỉnh tải theo ngày
            String calculatedStatus = effortCalc.utilizationStatus(peak);

            // Giả lập trạng thái nghỉ phép nếu trạng thái nhân sự trong DB là OnLeave
            if ("ON_LEAVE".equalsIgnoreCase(staff.getStatus())) {
                calculatedStatus = "on_leave";
            }

            // Lấy email từ Account liên kết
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
                .allocationPercent(toPercent(peak))
                .remainingPercent(remainingOf(peak))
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
        Staff staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));

        BigDecimal peak = effortCalc.peakUtilizationFromToday(staff.getStaffId());

        String calculatedStatus = effortCalc.utilizationStatus(peak);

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
                .allocationPercent(toPercent(peak))
                .remainingPercent(remainingOf(peak))
                .status(calculatedStatus)
                .skills(realSkills)
                .note(null) // DB không có cột lưu ghi chú nhân sự — trước đây bị hardcode 1 câu giả cho mọi người
                .currentAssignments(activeAssigns)
                .build();
    }

    @Transactional
    public void updateResource(Integer id, UpdateResourceRequest req) {
        Staff staff = staffRepo.findById(id)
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

    /** Ép đỉnh tải về số nguyên vì DTO (do người khác phụ trách) đang khai báo {@code int}. */
    private int toPercent(BigDecimal peak) {
        return peak == null ? 0 : peak.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    public List<String> getDepartments() {
        // getResources() phía trên: field department = staff.getTeam().getTeamName())
        return teamRepo.findByDeletedFalseOrderByTeamName().stream()
            .map(t -> t.getTeamName())
            .collect(Collectors.toList());
    }

    /**
     * Phần công suất còn trống so với trần, tính sẵn ở backend để giao diện không
     * phải làm phép trừ {@code 100 - used} — phép trừ đó là quy tắc nghiệp vụ và
     * chỉ được tồn tại ở tầng service.
     */
    private int remainingOf(java.math.BigDecimal peak) {
        java.math.BigDecimal left = EffortCalculationService.FULL_CAPACITY
                .subtract(peak != null ? peak : java.math.BigDecimal.ZERO);
        if (left.signum() < 0) {
            left = java.math.BigDecimal.ZERO;
        }
        return left.setScale(0, java.math.RoundingMode.HALF_UP).intValue();
    }
}