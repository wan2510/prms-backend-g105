package com.g105.prms_backend.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.HrStaffingReportDto;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.util.HrStatus;
import com.g105.prms_backend.util.SpreadsheetWriter;

import lombok.RequiredArgsConstructor;


@Service
@RequiredArgsConstructor
public class HrReportService {

    private final StaffMemberRepository staffRepo;
    private final HiringRequestRepository hiringRepo;
    private final SkillUpdateRequestRepository skillRequestRepo;
    private final AuditService audit;
    private final CurrentUserService currentUser;

    public HrStaffingReportDto report(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new AppException("Khoảng thời gian là bắt buộc", HttpStatus.BAD_REQUEST);
        }
        if (to.isBefore(from)) {
            throw new AppException("From date must not be later than To date", HttpStatus.BAD_REQUEST);
        }

        List<StaffMember> all = staffRepo.findByDeletedFalse();

        List<HrStaffingReportDto.StaffChange> newHires = all.stream()
                .filter(s -> s.getActiveFrom() != null
                        && !s.getActiveFrom().isBefore(from) && !s.getActiveFrom().isAfter(to))
                .sorted((a, b) -> a.getActiveFrom().compareTo(b.getActiveFrom()))
                .map(s -> change(s, s.getActiveFrom()))
                .collect(Collectors.toList());

        // Resignation = employment ended in the period (active_to within range),
        // or staff moved to RESIGNED/TERMINATED with an end date in range.
        List<HrStaffingReportDto.StaffChange> resignations = all.stream()
                .filter(s -> s.getActiveTo() != null
                        && !s.getActiveTo().isBefore(from) && !s.getActiveTo().isAfter(to))
                .sorted((a, b) -> a.getActiveTo().compareTo(b.getActiveTo()))
                .map(s -> change(s, s.getActiveTo()))
                .collect(Collectors.toList());

        Map<String, Long> recruitmentByStatus = new LinkedHashMap<>();
        hiringRepo.findAllByOrderByCreatedAtDesc().stream()
                .filter(h -> h.getCreatedAt() != null)
                .filter(h -> {
                    LocalDate d = h.getCreatedAt().toLocalDate();
                    return !d.isBefore(from) && !d.isAfter(to);
                })
                .forEach(h -> recruitmentByStatus.merge(
                        h.getStatus() != null ? h.getStatus().toUpperCase() : "UNKNOWN", 1L, Long::sum));

        long evaluationsCompleted = skillRequestRepo.findAllActive().stream()
                .filter(r -> r.getAssessedAt() != null)
                .filter(r -> {
                    LocalDate d = r.getAssessedAt().toLocalDate();
                    return !d.isBefore(from) && !d.isAfter(to);
                })
                .count();
        long skillUpdatesApplied = skillRequestRepo.findAllActive().stream()
                .filter(r -> HrStatus.is(r.getStatus(), HrStatus.SKILL_REQ_COMPLETED)
                        && r.getDecidedAt() != null)
                .filter(r -> {
                    LocalDate d = r.getDecidedAt().toLocalDate();
                    return !d.isBefore(from) && !d.isAfter(to);
                })
                .count();

        return HrStaffingReportDto.builder()
                .fromDate(from)
                .toDate(to)
                .newHiresCount(newHires.size())
                .resignationsCount(resignations.size())
                .recruitmentByStatus(recruitmentByStatus)
                .trainingNote(evaluationsCompleted + " lượt đánh giá kỹ năng đã thực hiện, "
                        + skillUpdatesApplied + " hồ sơ được HR cập nhật kỹ năng trong kỳ.")
                .newHires(newHires)
                .resignations(resignations)
                .build();
    }

    /** UC-40 step 5 — export of the current report view, generated backend-side. */
    public byte[] exportXlsx(LocalDate from, LocalDate to) {
        HrStaffingReportDto r = report(from, to);

        List<String[]> summary = new ArrayList<>();
        summary.add(new String[]{"Từ ngày", String.valueOf(r.getFromDate())});
        summary.add(new String[]{"Đến ngày", String.valueOf(r.getToDate())});
        summary.add(new String[]{"Số nhân viên mới", String.valueOf(r.getNewHiresCount())});
        summary.add(new String[]{"Số nhân viên nghỉ việc", String.valueOf(r.getResignationsCount())});
        r.getRecruitmentByStatus().forEach((status, count) ->
                summary.add(new String[]{"Yêu cầu tuyển dụng - " + status, String.valueOf(count)}));
        summary.add(new String[]{"Đào tạo", r.getTrainingNote()});

        List<SpreadsheetWriter.SheetData> sheets = new ArrayList<>();
        sheets.add(new SpreadsheetWriter.SheetData("Tong_Quan",
                new String[]{"Chỉ số", "Giá trị"}, summary));
        sheets.add(new SpreadsheetWriter.SheetData("Nhan_Vien_Moi",
                new String[]{"Họ tên", "Team", "Ngày bắt đầu"},
                r.getNewHires().stream()
                        .map(c -> new String[]{c.getFullName(), nz(c.getTeam()), String.valueOf(c.getDate())})
                        .collect(Collectors.toList())));
        sheets.add(new SpreadsheetWriter.SheetData("Nghi_Viec",
                new String[]{"Họ tên", "Team", "Ngày kết thúc"},
                r.getResignations().stream()
                        .map(c -> new String[]{c.getFullName(), nz(c.getTeam()), String.valueOf(c.getDate())})
                        .collect(Collectors.toList())));

        byte[] file = SpreadsheetWriter.toXlsx(sheets);
        audit.log(currentUser.getAccount(), "HrReport", 0, "EXPORT", null,
                "{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}");
        return file;
    }

    private static String nz(String s) {
        return s != null ? s : "";
    }

    private HrStaffingReportDto.StaffChange change(StaffMember s, LocalDate date) {
        return HrStaffingReportDto.StaffChange.builder()
                .staffId(s.getStaffId())
                .fullName(s.getFullName())
                .team(s.getTeam() != null ? s.getTeam().getTeamName() : null)
                .date(date)
                .build();
    }
}
