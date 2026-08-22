package com.g105.prms_backend.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * Cung cấp SỐ LIỆU THẬT (system-generated data) để điền sẵn vào template báo cáo.
 *
 * <p>Nguyên tắc: chỉ trả về các con số lấy được một cách CHẮC CHẮN từ repository
 * có sẵn (đếm bản ghi) — không bịa, không tính gần đúng gây hiểu nhầm. Nhãn trả
 * về là nhãn người-đọc ("Total Staff", "Active Projects"), KHÔNG phải khóa code.
 * Người gửi sẽ tự bổ sung phần nhận định (Current Situation / Issues /
 * Recommendation) trong file Word.
 */
@Service
@RequiredArgsConstructor
public class ReportDataService {

    private final StaffMemberRepository staffRepo;
    private final ProjectRepository projectRepo;
    private final ConflictCaseRepository conflictRepo;

    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    /**
     * Trả về danh sách nhãn→giá trị (giữ thứ tự) cho phần "Report Information" và
     * phần số liệu tổng hợp, tuỳ theo loại báo cáo.
     */
    public Map<String, String> summary(String typeCode, Account account, String period) {
        long totalStaff = safe(staffRepo::count);
        long activeStaff = safe(staffRepo::countActiveRecords);
        long activeProjects = safeSize(projectRepo.findByDeletedFalseOrderByCreatedAtDesc().size());
        long openConflicts = conflictRepo.findAllByOrderByDetectedAtDesc().stream()
                .filter(c -> c.getStatus() == null || !"CLOSED".equalsIgnoreCase(c.getStatus()))
                .count();

        Map<String, String> m = new LinkedHashMap<>();
        // ── 1. Report Information (chung cho mọi loại) ──
        m.put("User Account", account.getUsername());
        m.put("Role", account.getRole() != null ? account.getRole().getName() : "");
        m.put("Reporting Period", period != null && !period.isBlank() ? period : "");
        m.put("Report Date", LocalDate.now().format(D));

        // ── 2. Số liệu tổng hợp theo loại báo cáo ──
        String code = typeCode == null ? "" : typeCode.toUpperCase();
        switch (code) {
            case "WORKFORCE", "EMPLOYEE_CAPACITY" -> {
                m.put("Total Staff", String.valueOf(totalStaff));
                m.put("Active Staff", String.valueOf(activeStaff));
                m.put("Inactive Staff", String.valueOf(Math.max(0, totalStaff - activeStaff)));
            }
            case "PROJECT_STATUS", "TEAM_ALLOCATION", "ALLOCATION_STATUS" -> {
                m.put("Active Projects", String.valueOf(activeProjects));
                m.put("Total Staff", String.valueOf(totalStaff));
                m.put("Open Conflict Cases", String.valueOf(openConflicts));
            }
            case "RESOURCE_ALLOCATION", "RESOURCE_REQUIREMENT", "TEAM_RESOURCE" -> {
                m.put("Total Staff", String.valueOf(totalStaff));
                m.put("Active Staff", String.valueOf(activeStaff));
                m.put("Active Projects", String.valueOf(activeProjects));
                m.put("Open Conflict Cases", String.valueOf(openConflicts));
            }
            default -> {
                m.put("Total Staff", String.valueOf(totalStaff));
                m.put("Active Projects", String.valueOf(activeProjects));
            }
        }
        return m;
    }

    private long safe(java.util.function.LongSupplier s) {
        try {
            return s.getAsLong();
        } catch (Exception e) {
            return 0L;
        }
    }

    private long safeSize(int n) {
        return Math.max(0, n);
    }
}
