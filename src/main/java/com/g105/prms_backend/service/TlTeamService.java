package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.model.dto.team.TeamProjectOptionDto;
import com.g105.prms_backend.model.dto.team.TlAssignRequest;
import com.g105.prms_backend.model.dto.team.TlTeamMemberDto;
import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * FT-13/33 — Department Lead quản lý team & gán thành viên vào dự án.
 * Theo PRD (Actor Definitions), Teamlead "reviews and assigns ... for their
 * team". Gán = tạo Allocation thật + phát hiện over-allocation (GBR-01), tuỳ
 * chọn tạo work item ghi nhận trên Azure DevOps.
 */
@Service
@RequiredArgsConstructor
public class TlTeamService {

    private final StaffMemberRepository staffRepo;
    private final AssignmentRepository assignmentRepo;
    private final ProjectRepository projectRepo;
    private final ConflictService conflictService;
    private final AzureDevOpsClient azure;
    private final CurrentUserService currentUser;
    private final EffortCalculationService effortCalc;
    private final NotificationService notificationService;

    // ── đọc ─────────────────────────────────────────────────────────────

    public List<TlTeamMemberDto> listMembers() {
        Integer me = currentUser.getStaff().getStaffId();
        List<Staff> members = staffRepo.findTeamMembersByTeamLead(me);
        Map<Integer, BigDecimal> peaks = peaksOf(members);
        return members.stream().map(s -> {
            BigDecimal total = peaks.getOrDefault(s.getStaffId(), BigDecimal.ZERO);
            List<String> projs = assignmentRepo.findActiveByStaff(s.getStaffId()).stream()
                    .filter(a -> a.getProject() != null)
                    .map(a -> a.getProject().getProjectName())
                    .distinct().collect(Collectors.toList());
            return TlTeamMemberDto.builder()
                    .staffId(s.getStaffId())
                    .fullName(s.getFullName())
                    .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                    .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                    .status(s.getStatus())
                    .totalAllocationPercent(total != null ? total.intValue() : 0)
                    .activeProjectCount(projs.size())
                    .projectNames(projs)
                    .build();
        }).collect(Collectors.toList());
    }

    /**
     * SCR-48 — ứng viên cho allocation: CHỈ nhân sự role STAFF trong team TL
     * (loại chính TL và các role khác). Dùng cho dropdown "Gửi nhân sự".
     */
    public List<TlTeamMemberDto> listStaffCandidates() {
        Integer me = currentUser.getStaff().getStaffId();
        List<Staff> members = staffRepo.findStaffCandidatesByTeamLead(me);
        Map<Integer, BigDecimal> peaks = peaksOf(members);
        return members.stream().map(s -> {
            BigDecimal total = peaks.getOrDefault(s.getStaffId(), BigDecimal.ZERO);
            List<String> projs = assignmentRepo.findActiveByStaff(s.getStaffId()).stream()
                    .filter(a -> a.getProject() != null)
                    .map(a -> a.getProject().getProjectName())
                    .distinct().collect(Collectors.toList());
            return TlTeamMemberDto.builder()
                    .staffId(s.getStaffId())
                    .fullName(s.getFullName())
                    .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                    .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                    .status(s.getStatus())
                    .totalAllocationPercent(total != null ? total.intValue() : 0)
                    .activeProjectCount(projs.size())
                    .projectNames(projs)
                    .build();
        }).collect(Collectors.toList());
    }

    public List<TeamProjectOptionDto> assignableProjects() {
        return projectRepo.findAll().stream()
                .filter(p -> !p.isDeleted())
                .map(p -> new TeamProjectOptionDto(p.getProjectId(), p.getProjectName(),
                        p.getAzureDevopsProjectId() != null && !p.getAzureDevopsProjectId().isBlank()))
                .collect(Collectors.toList());
    }

    public List<MyAssignmentDto> memberAssignments(Integer staffId) {
        requireTeamMember(staffId);
        return assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .filter(a -> !a.isDeleted())
                .map(a -> MyAssignmentDto.builder()
                        .assignmentId(a.getAssignmentId())
                        .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                        .allocationPercent(a.getAllocationPercent())
                        .startDate(a.getStartDate())
                        .endDate(a.getEndDate())
                        .status(a.getStatus())
                        .build())
                .collect(Collectors.toList());
    }

    // ── gán / gỡ ────────────────────────────────────────────────────────

    @Transactional
    public void assign(TlAssignRequest req) {
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải >= ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
        Staff staff = requireTeamMember(req.getStaffId());
        Project project = projectRepo.findById(req.getProjectId())
                .orElseThrow(() -> new AppException("Không tìm thấy dự án", HttpStatus.NOT_FOUND));

        // Tỉ lệ phân bổ được SINH RA từ số giờ kế hoạch, không nhận từ form.
        java.math.BigDecimal percent = effortCalc.reservationPercentFromHours(
                req.getPlannedHours(), req.getStartDate(), req.getEndDate());

        Allocation a = Allocation.builder()
                .staff(staff)
                .project(project)
                .allocationPercent(percent)
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .status("Active")
                .azureSyncStatus("NotRequired")
                .deleted(false)
                .build();
        a = assignmentRepo.save(a);

        // FT-22: thông báo in-app cho staff vừa được phân công.
        // Dùng `percent` đã tính từ plannedHours — form không còn gửi allocationPercent.
        notificationService.notifyStaff(staff.getStaffId(), NotificationService.EVT_ASSIGNMENT,
                "Bạn được phân công vào dự án mới",
                "Bạn được gán vào dự án \"" + project.getProjectName() + "\" ("
                        + effortCalc.forDisplay(percent) + "%) từ " + req.getStartDate()
                        + " đến " + req.getEndDate() + ".");

        // GBR-01: phát hiện over-allocation ngay sau khi gán
        conflictService.checkAndCreateConflictCase(staff.getStaffId());

        // Ghi nhận lên Azure (best-effort, không chặn nghiệp vụ - GBR-08)
        String azureProjectId = project.getAzureDevopsProjectId();
        if (req.isSyncToAzure() && azure.isConfigured()
                && azureProjectId != null && !azureProjectId.isBlank()) {
            try {
                azure.createWorkItem(azureProjectId, "Task",
                        "Phân công: " + staff.getFullName() + " (" + percent + "%)",
                        "PRMS assignment " + req.getStartDate() + " → " + req.getEndDate());
                a.setAzureSyncStatus("SYNCED");
            } catch (Exception e) {
                a.setAzureSyncStatus("FAILED");
            }
            assignmentRepo.save(a);
        }
    }

    @Transactional
    public void removeAssignment(Long assignmentId) {
        Allocation a = assignmentRepo.findById(assignmentId)
                .filter(x -> !x.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy phân công", HttpStatus.NOT_FOUND));
        if (a.getStaff() == null) {
            throw new AppException("Phân công không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        requireTeamMember(a.getStaff().getStaffId());
        a.setDeleted(true);
        a.setStatus("Cancelled");
        assignmentRepo.save(a);
        conflictService.checkAndCreateConflictCase(a.getStaff().getStaffId());
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private Staff requireTeamMember(Integer staffId) {
        Integer me = currentUser.getStaff().getStaffId();
        Staff staff = staffRepo.findById(staffId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân sự", HttpStatus.NOT_FOUND));
        if (staff.getTeam() == null || staff.getTeam().getTeamLead() == null
                || !me.equals(staff.getTeam().getTeamLead().getStaffId())) {
            throw new AppException("Nhân sự này không thuộc team bạn phụ trách", HttpStatus.FORBIDDEN);
        }
        return staff;
    }

    /**
     * Đỉnh tải theo ngày của cả danh sách trong một truy vấn — tránh mỗi thành viên
     * một lần đi lại CSDL khi dựng bảng thành viên team.
     */
    private Map<Integer, BigDecimal> peaksOf(List<Staff> members) {
        return effortCalc.peakUtilizationOf(
                members.stream().map(Staff::getStaffId).collect(Collectors.toList()));
    }
}
