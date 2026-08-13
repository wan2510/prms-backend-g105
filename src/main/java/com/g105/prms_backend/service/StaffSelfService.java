package com.g105.prms_backend.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.dashboard.StaffDashboardDto;
import com.g105.prms_backend.model.dto.effort.StaffAllocationCalendarDto;
import com.g105.prms_backend.model.dto.effort.StaffEffortTimelineDto;
import com.g105.prms_backend.model.dto.staffself.MyAssignmentDto;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffSelfService {

    private static final Set<String> OPEN_SKILL_REQ = Set.of("PENDING", "SCHEDULED", "REVIEWED");

    private final AssignmentRepository assignmentRepo;
    private final SkillUpdateRequestRepository skillRequestRepo;
    private final UserAccountRepository userRepo;
    private final EffortCalculationService effortCalc;

    private Staff currentStaff() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        var account = userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản người dùng", HttpStatus.UNAUTHORIZED));
        return account.getStaff();
    }

    private Integer currentStaffId() {
        return currentStaff().getStaffId();
    }

    /**
     * Dải tải theo thời gian của CHÍNH người đăng nhập.
     *
     * <p>Vì sao cần endpoint riêng: các timeline hiện có nằm dưới /api/conflicts và
     * đòi role quản lý (RM/PM/TL/HR/DIRECTOR) cùng một staffId tuỳ ý — nhân viên
     * không gọi được, nên trước đây họ chỉ thấy danh sách task mà không thấy mình
     * bận bao nhiêu. Ở đây staffId lấy từ phiên đăng nhập nên không có đường xem
     * tải của người khác.
     *
     * @param from mốc đầu; mặc định đầu tháng hiện tại để nhìn được cả phần đã qua
     * @param to   mốc cuối; mặc định 3 tháng sau mốc đầu
     * @throws AppException khi khoảng thời gian đảo ngược
     */
    public StaffEffortTimelineDto getMyEffortTimeline(LocalDate from, LocalDate to) {
        Staff me = currentStaff();
        LocalDate f = from != null ? from : LocalDate.now().withDayOfMonth(1);
        LocalDate t = to != null ? to : f.plusMonths(3);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                    HttpStatus.BAD_REQUEST);
        }
        return effortCalc.timelineOf(me, f, t);
    }

    /**
     * ALLOCATION EFFORT theo NGÀY (dạng lịch T2–T6) của CHÍNH người đăng nhập — cho
     * màn "Công việc của tôi". staffId lấy từ phiên nên không xem được tải người khác.
     */
    public StaffAllocationCalendarDto getMyAllocationCalendar(LocalDate from, LocalDate to) {
        Staff me = currentStaff();
        LocalDate f = from != null ? from : LocalDate.now().withDayOfMonth(1);
        LocalDate t = to != null ? to : f.plusMonths(3);
        if (t.isBefore(f)) {
            throw new AppException("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu",
                    HttpStatus.BAD_REQUEST);
        }
        return effortCalc.allocationCalendar(me, f, t);
    }

    public List<MyAssignmentDto> getMyAssignments() {
        var staffId = currentStaffId();
        int peak = myPeakPercent(staffId);
        return assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .map(a -> MyAssignmentDto.builder()
                .assignmentId(a.getAssignmentId())
                .projectId(a.getProject() != null ? a.getProject().getProjectId() : null)
                .projectCode(a.getProject() != null ? a.getProject().getProjectCode() : null)
                .projectName(a.getProject() != null ? a.getProject().getProjectName() : null)
                // PM phụ trách dự án + team của chính mình — SCR-24.
                .projectManagerName(a.getProject() != null && a.getProject().getOwnerPm() != null
                        ? a.getProject().getOwnerPm().getFullName() : null)
                .teamName(a.getStaff() != null && a.getStaff().getTeam() != null
                        ? a.getStaff().getTeam().getTeamName() : null)
                .allocationPercent(a.getAllocationPercent())
                .startDate(a.getStartDate())
                .endDate(a.getEndDate())
                .status(a.getStatus())
                .staffPeakUtilizationPercent(peak)
                .build())
                .collect(Collectors.toList());
    }

    public List<MyAssignmentDto> getMyUpcomingAssignments() {
        LocalDate today = LocalDate.now();
        return getMyAssignments().stream()
                .filter(a -> a.getEndDate() == null || !a.getEndDate().isBefore(today))
                .collect(Collectors.toList());
    }

    /** SCR-23 — Staff dashboard: số liệu thật của chính nhân sự đăng nhập. */
    public StaffDashboardDto getDashboard() {
        Integer staffId = currentStaffId();
        LocalDate today = LocalDate.now();

        long activeProjects = assignmentRepo.findActiveByStaff(staffId).stream()
                .filter(a -> a.getProject() != null)
                .map(a -> a.getProject().getProjectId())
                .distinct()
                .count();

        // Đỉnh tải theo ngày trong cửa sổ sắp tới, thay cho cách cộng dồn phần trăm
        // phân bổ cũ (không lọc theo thời gian nên người đã xong việc vẫn hiện bận).
        int totalAllocationPercent = effortCalc.peakUtilizationFromToday(staffId)
                .setScale(0, java.math.RoundingMode.HALF_UP).intValue();

        long upcoming = assignmentRepo.findAllByStaffOrderByStartDateDesc(staffId).stream()
                .filter(a -> a.getStartDate() != null && a.getStartDate().isAfter(today))
                .count();

        long openSkillRequests = skillRequestRepo.findByStaff(staffId).stream()
                .filter(r -> r.getStatus() != null && OPEN_SKILL_REQ.contains(r.getStatus().toUpperCase()))
                .count();

        return StaffDashboardDto.builder()
                .activeProjectCount(activeProjects)
                .totalAllocationPercent(totalAllocationPercent)
                .upcomingAssignmentCount(upcoming)
                .openSkillRequestCount(openSkillRequests)
                .build();
    }

    /**
     * Đỉnh tải theo ngày của một nhân sự, làm tròn về số nguyên để gắn vào DTO hiển thị.
     * Gọi đúng một lần cho mỗi lần dựng danh sách chứ không gọi trong vòng lặp.
     */
    private int myPeakPercent(Integer staffId) {
        return effortCalc.peakUtilizationFromToday(staffId)
                .setScale(0, java.math.RoundingMode.HALF_UP).intValue();
    }
}
