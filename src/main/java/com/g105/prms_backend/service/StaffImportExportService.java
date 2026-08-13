package com.g105.prms_backend.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.StaffImportResultDto;
import com.g105.prms_backend.model.entity.ImportBatch;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.SkillSet;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Department;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.ImportBatchRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;
import com.g105.prms_backend.util.PasswordGenerator;
import com.g105.prms_backend.util.SpreadsheetWriter;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffImportExportService {

    public static final String[] TEMPLATE_COLUMNS = {
            "employee_code", "full_name", "email", "username", "phone", "team",
            "job_position", "job_level", "skills", "contract_type", "start_date"
    };

    private static final Set<String> CONTRACT_TYPES = Set.of(
            "FullTime", "PartTime", "Contractor", "Intern", "Freelance");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final StaffMemberRepository staffRepo;
    private final UserAccountRepository userRepo;
    private final TeamRepository teamRepo;
    private final RoleRepository roleRepo;
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    private final ImportBatchRepository importBatchRepo;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    // ─────────────────────────── UC-13: EXPORT ───────────────────────────

    public byte[] exportNewStaffAccounts(LocalDate from, LocalDate to, String format) {
        if (from == null || to == null) {
            throw new AppException("Khoảng thời gian là bắt buộc", HttpStatus.BAD_REQUEST);
        }
        if (to.isBefore(from)) {
            throw new AppException("From date must not be later than To date",
                    HttpStatus.BAD_REQUEST);
        }
        OffsetDateTime fromTs = from.atStartOfDay().atOffset(OffsetDateTime.now().getOffset());
        OffsetDateTime toTs = to.plusDays(1).atStartOfDay().atOffset(OffsetDateTime.now().getOffset());

        List<Account> accounts = userRepo.findCreatedBetween(fromTs, toTs);
        // AF-01: no matching staff → no file
        if (accounts.isEmpty()) {
            throw new AppException("No new staff accounts found for the selected period.",
                    HttpStatus.NOT_FOUND);
        }

        String[] header = {"Employee Code", "Full Name", "Username", "Email",
                "Job Level", "Job Position", "Account Status"};
        List<String[]> rows = new ArrayList<>();
        for (Account a : accounts) {
            Staff s = a.getStaff();
            rows.add(new String[]{
                    s != null ? nullSafe(s.getEmployeeCode()) : "",
                    s != null ? nullSafe(s.getFullName()) : "",
                    nullSafe(a.getUsername()),
                    nullSafe(a.getEmail()),
                    s != null && s.getJobLevel() != null ? s.getJobLevel().getName() : "",
                    s != null && s.getJobPosition() != null ? s.getJobPosition().getName() : "",
                    nullSafe(a.getStatus())
            });
        }

        byte[] file = "xlsx".equalsIgnoreCase(format)
                ? SpreadsheetWriter.toXlsx(header, rows)
                : SpreadsheetWriter.toCsv(header, rows);

        // SystemLog entry recording the export
        audit.log(currentUser.getAccount(), "StaffExport", 0, "EXPORT",
                null, "{\"from\":\"" + from + "\",\"to\":\"" + to + "\",\"rows\":" + rows.size() + "}");
        return file;
    }

    // ─────────────────────────── UC-14: IMPORT ───────────────────────────

    /**
     * File mẫu HR tải về để nhập nhân sự. Trả về .xlsx THẬT (Apache POI) — mỗi ô
     * chứa ĐÚNG MỘT giá trị, mở trực tiếp bằng Excel không bị dồn cột như CSV cũ.
     * (Trước đây gọi toCsv nhưng UI đặt tên "Tải mẫu Excel" → Excel không tách cột.)
     */
    public byte[] importTemplate() {
        List<String[]> example = java.util.Collections.singletonList(new String[]{
            "EMP-001", "Nguyen Van A", "a.nguyen@company.com", "a.nguyen", "0900000000",
            "Team Alpha", "Backend Developer", "Junior", "Java", "FullTime",
            LocalDate.now().toString()
        });
        return SpreadsheetWriter.toXlsx(TEMPLATE_COLUMNS, example);
    }

    @Transactional
    public StaffImportResultDto importStaff(MultipartFile file, boolean dryRun) {
        String filename = file.getOriginalFilename() != null
                ? file.getOriginalFilename() : "import";
        String lower = filename.toLowerCase(Locale.ROOT);

        // unsupported format is rejected immediately
        if (!lower.endsWith(".csv") && !lower.endsWith(".xlsx")) {
            throw new AppException("Unsupported file format. Please use the provided template.",
                    HttpStatus.BAD_REQUEST);
        }

        List<String[]> rows;
        try {
            rows = lower.endsWith(".csv")
                    ? parseCsv(file.getBytes())
                    : parseXlsx(file.getBytes());
        } catch (IOException e) {
            throw new AppException("Không đọc được file tải lên", HttpStatus.BAD_REQUEST);
        }
        if (rows.isEmpty()) {
            throw new AppException("File không có dòng dữ liệu nào", HttpStatus.BAD_REQUEST);
        }

        List<StaffImportResultDto.RowError> errors = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();
        Set<String> seenUsernames = new HashSet<>();
        int created = 0;
        int updated = 0;

        for (int i = 0; i < rows.size(); i++) {
            int rowNo = i + 1;
            String[] c = rows.get(i);
            String code = get(c, 0);
            try {
                RowOutcome outcome = processRow(c, seenCodes, seenEmails, seenUsernames, dryRun);
                if (outcome == RowOutcome.CREATED) {
                    created++;
                } else {
                    updated++;
                }
            } catch (RowException ex) {
                errors.add(StaffImportResultDto.RowError.builder()
                        .row(rowNo).employeeCode(code).error(ex.getMessage()).build());
            }
        }

        Long batchId = null;
        if (!dryRun) {
            ImportBatch batch = importBatchRepo.save(ImportBatch.builder()
                    .importedBy(currentUser.getAccount())
                    .sourceFilename(filename)
                    .totalRows(rows.size())
                    .createdCount(created)
                    .updatedCount(updated)
                    .failedCount(errors.size())
                    .errorLog(errorsAsJson(errors))
                    .build());
            batchId = batch.getBatchId();
            audit.log(currentUser.getAccount(), "ImportBatch", batchId, "IMPORT", null,
                    "{\"total\":" + rows.size() + ",\"created\":" + created
                            + ",\"updated\":" + updated + ",\"failed\":" + errors.size() + "}");
        }

        return StaffImportResultDto.builder()
                .dryRun(dryRun)
                .totalRows(rows.size())
                .createdCount(created)
                .updatedCount(updated)
                .failedCount(errors.size())
                .errors(errors)
                .importBatchId(batchId)
                .build();
    }

    private enum RowOutcome { CREATED, UPDATED }

    private static final class RowException extends RuntimeException {
        RowException(String msg) {
            super(msg);
        }
    }

    private RowOutcome processRow(String[] c, Set<String> seenCodes, Set<String> seenEmails,
                                  Set<String> seenUsernames, boolean dryRun) {
        String code = get(c, 0);
        String fullName = get(c, 1);
        String email = get(c, 2);
        String username = get(c, 3);
        String phone = get(c, 4);
        String teamName = get(c, 5);
        String positionName = get(c, 6);
        String levelName = get(c, 7);
        String skillNames = get(c, 8);
        String contractType = get(c, 9);
        String startDateRaw = get(c, 10);

        // Required fields (UC-01 request-field rules apply to imported rows too)
        if (code.isBlank()) {
            throw new RowException("Employee Code là bắt buộc");
        }
        if (fullName.isBlank() || fullName.length() > 100) {
            throw new RowException("Full Name là bắt buộc, tối đa 100 ký tự");
        }
        if (email.isBlank() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new RowException("Email không hợp lệ");
        }
        LocalDate startDate;
        try {
            startDate = LocalDate.parse(startDateRaw, DATE);
        } catch (Exception e) {
            throw new RowException("start_date phải theo định dạng yyyy-MM-dd");
        }
        if (startDate.isAfter(LocalDate.now())) {
            throw new RowException("Start Date không được sau ngày hôm nay");
        }
        String contract = contractType.isBlank() ? "FullTime" : contractType;
        if (CONTRACT_TYPES.stream().noneMatch(t -> t.equalsIgnoreCase(contract))) {
            throw new RowException("contract_type không hợp lệ (FullTime/PartTime/Contractor/Intern/Freelance)");
        }

        // uniqueness within the file
        if (!seenCodes.add(code.toLowerCase(Locale.ROOT))) {
            throw new RowException("Employee Code bị trùng trong file");
        }
        if (!seenEmails.add(email.toLowerCase(Locale.ROOT))) {
            throw new RowException("Email bị trùng trong file");
        }
        if (!username.isBlank() && !seenUsernames.add(username.toLowerCase(Locale.ROOT))) {
            throw new RowException("Username bị trùng trong file");
        }

        // dictionary values must exist (by exact, case-insensitive name)
        JobPosition position = positionName.isBlank() ? null
                : jobPositionRepo.findByActiveTrueOrderByName().stream()
                        .filter(p -> p.getName().equalsIgnoreCase(positionName))
                        .findFirst()
                        .orElseThrow(() -> new RowException(
                                "Unknown value — check dictionary spelling (job_position: " + positionName + ")"));
        JobLevel level = levelName.isBlank() ? null
                : jobLevelRepo.findAllByOrderBySortOrderAsc().stream()
                        .filter(JobLevel::isActive)
                        .filter(l -> l.getName().equalsIgnoreCase(levelName))
                        .findFirst()
                        .orElseThrow(() -> new RowException(
                                "Unknown value — check dictionary spelling (job_level: " + levelName + ")"));
        Set<SkillSet> skills = new LinkedHashSet<>();
        if (!skillNames.isBlank()) {
            List<SkillSet> activeSkills = skillsetRepo.findByActiveTrueOrderByName();
            for (String raw : skillNames.split(";")) {
                String name = raw.trim();
                if (name.isEmpty()) {
                    continue;
                }
                skills.add(activeSkills.stream()
                        .filter(s -> s.getName().equalsIgnoreCase(name))
                        .findFirst()
                        .orElseThrow(() -> new RowException(
                                "Unknown value — check dictionary spelling (skill: " + name + ")")));
            }
        }
        Department team = null;
        if (!teamName.isBlank()) {
            team = teamRepo.findByDeletedFalseOrderByTeamName().stream()
                    .filter(t -> t.getTeamName().equalsIgnoreCase(teamName))
                    .findFirst()
                    .orElseThrow(() -> new RowException("Team không tồn tại: " + teamName));
        }

        // Existing employee code → update; otherwise create (UC-14 step 4/6)
        Optional<Staff> existing = staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse(code);

        // email must not belong to a different staff member's account
        Optional<Account> emailOwner = userRepo.findByEmailAndDeletedFalse(email);
        if (emailOwner.isPresent()) {
            Integer ownerStaffId = emailOwner.get().getStaff() != null
                ? emailOwner.get().getStaff().getStaffId() : null;
            // avoid method reference to prevent null-safety unchecked conversion warning
            Integer targetStaffId = existing.map(s -> s.getStaffId()).orElse(null);
            if (!Objects.equals(ownerStaffId, targetStaffId)) {
                throw new RowException("Email đã được sử dụng bởi nhân viên khác");
            }
        }

        if (dryRun) {
            return existing.isPresent() ? RowOutcome.UPDATED : RowOutcome.CREATED;
        }

        if (existing.isPresent()) {
            Staff s = existing.get();
            s.setFullName(fullName);
            s.setPhone(phone.isBlank() ? s.getPhone() : phone);
            s.setContractType(normalizeContract(contract));
            s.setActiveFrom(startDate);
            if (team != null) {
                s.setTeam(team);
            }
            if (position != null) {
                s.setJobPosition(position);
            }
            if (level != null) {
                s.setJobLevel(level);
            }
            if (!skills.isEmpty()) {
                s.getSkills().clear();
                s.getSkills().addAll(skills);
            }
            s.setUpdatedAt(OffsetDateTime.now());
            staffRepo.save(s);

            Account account = userRepo.findByStaff_StaffIdAndDeletedFalse(s.getStaffId()).orElse(null);
            if (account != null && !account.getEmail().equalsIgnoreCase(email)) {
                account.setEmail(email);
                account.setUpdatedAt(OffsetDateTime.now());
                userRepo.save(account);
            }
            return RowOutcome.UPDATED;
        }

        String user = username.isBlank() ? email.substring(0, email.indexOf('@')) : username;
        if (userRepo.findByUsernameAndDeletedFalse(user).isPresent()) {
            throw new RowException("Username đã tồn tại: " + user);
        }

        Staff s = Staff.builder()
                .employeeCode(code)
                .fullName(fullName)
                .phone(phone.isBlank() ? null : phone)
                .contractType(normalizeContract(contract))
                .activeFrom(startDate)
                .status(HrStatus.STAFF_ACTIVE)
                .team(team)
                .jobPosition(position)
                .jobLevel(level)
                .skills(new HashSet<>(skills))
                .build();
        s = staffRepo.save(s);

        Role staffRole = roleRepo.findByCode("STAFF")
                .orElseThrow(() -> new RowException("Vai trò STAFF chưa được cấu hình"));
        userRepo.save(Account.builder()
                .staff(s)
                .username(user)
                .email(email)
                .passwordHash(passwordEncoder.encode(PasswordGenerator.generate()))
                .role(staffRole)
                .status(HrStatus.ACCOUNT_ACTIVE)
                .build());
        return RowOutcome.CREATED;
    }

    private String normalizeContract(String contract) {
        return CONTRACT_TYPES.stream()
                .filter(t -> t.equalsIgnoreCase(contract))
                .findFirst()
                .orElse("FullTime");
    }

    // ─────────────────────────── file helpers ───────────────────────────

    private static String nullSafe(String s) {
        return s != null ? s : "";
    }

    private static String get(String[] arr, int idx) {
        return idx < arr.length && arr[idx] != null ? arr[idx].trim() : "";
    }

    private static List<String[]> parseCsv(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        List<String[]> out = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                cells.add(cur.toString());
                cur.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                cells.add(cur.toString());
                cur.setLength(0);
                if (cells.stream().anyMatch(s -> !s.isBlank())) {
                    out.add(cells.toArray(new String[0]));
                }
                cells = new ArrayList<>();
            } else {
                cur.append(ch);
            }
        }
        if (cur.length() > 0 || !cells.isEmpty()) {
            cells.add(cur.toString());
            if (cells.stream().anyMatch(s -> !s.isBlank())) {
                out.add(cells.toArray(new String[0]));
            }
        }
        // drop the header row (template columns)
        if (!out.isEmpty() && get(out.get(0), 0).equalsIgnoreCase(TEMPLATE_COLUMNS[0])) {
            out.remove(0);
        }
        return out;
    }

    private static List<String[]> parseXlsx(byte[] bytes) throws IOException {
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            List<String[]> out = new ArrayList<>();
            for (Row row : sheet) {
                String[] cells = new String[TEMPLATE_COLUMNS.length];
                boolean any = false;
                for (int i = 0; i < TEMPLATE_COLUMNS.length; i++) {
                    Cell cell = row.getCell(i);
                    cells[i] = cell != null ? fmt.formatCellValue(cell).trim() : "";
                    any = any || !cells[i].isBlank();
                }
                if (any) {
                    out.add(cells);
                }
            }
            if (!out.isEmpty() && get(out.get(0), 0).equalsIgnoreCase(TEMPLATE_COLUMNS[0])) {
                out.remove(0);
            }
            return out;
        }
    }

    private static String errorsAsJson(List<StaffImportResultDto.RowError> errors) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < errors.size(); i++) {
            var e = errors.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"row\":").append(e.getRow())
                    .append(",\"employeeCode\":\"").append(escapeJson(e.getEmployeeCode()))
                    .append("\",\"error\":\"").append(escapeJson(e.getError())).append("\"}");
        }
        return sb.append(']').toString();
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
