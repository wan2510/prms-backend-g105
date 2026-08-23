package com.g105.prms_backend.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddressList;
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
import com.g105.prms_backend.util.StaffAccountGenerator;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffImportExportService {

    // ── Cột file mẫu import (map theo VỊ TRÍ, không theo tên hiển thị) ──────
    // KHÔNG còn employee_code / username: hệ thống tự sinh sau khi import (giống
    // luồng thêm tay). Header hiển thị có thể kèm ghi chú; parser chỉ dựa vào chỉ
    // số cột nên đổi chữ tiêu đề không làm vỡ việc đọc file.
    public static final String[] TEMPLATE_COLUMNS = {
            "full_name", "email", "phone", "job_position", "job_level", "team",
            "skills", "contract_type", "system_role", "start_date"
    };

    // Tiêu đề hiển thị trên dòng 1 của file mẫu (kèm ghi chú định dạng).
    private static final String[] TEMPLATE_HEADERS = {
            "full_name", "email", "phone", "job_position", "job_level", "team",
            "skills (nhiều kỹ năng, cách nhau bằng ;)", "contract_type",
            "system_role", "start_date (dd/mm/yyyy)"
    };

    private static final int COL_FULLNAME = 0;
    private static final int COL_EMAIL = 1;
    private static final int COL_PHONE = 2;
    private static final int COL_POSITION = 3;
    private static final int COL_LEVEL = 4;
    private static final int COL_TEAM = 5;
    private static final int COL_SKILLS = 6;
    private static final int COL_CONTRACT = 7;
    private static final int COL_ROLE = 8;
    private static final int COL_START = 9;

    private static final Set<String> CONTRACT_TYPES = Set.of(
            "FullTime", "PartTime", "Contractor", "Intern", "Freelance");
    private static final List<String> CONTRACT_TYPE_LIST = List.of(
            "FullTime", "PartTime", "Contractor", "Intern", "Freelance");
    // Vai trò hệ thống được phép gán khi import (khớp VALID_SYSTEM_ROLES ở FE).
    private static final List<String> ROLE_LIST = List.of(
            "STAFF", "TEAM_LEAD", "PROJECT_MANAGER", "RESOURCE_MANAGER", "HR");
    private static final Set<String> ALLOWED_ROLES = new HashSet<>(ROLE_LIST);

    // Ngày bắt đầu chấp nhận nhiều định dạng, ưu tiên dd/MM/yyyy theo yêu cầu.
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ISO_LOCAL_DATE, // yyyy-MM-dd (tương thích cũ)
    };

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
     * File mẫu HR tải về để nhập nhân sự (.xlsx THẬT, Apache POI).
     *
     * <ul>
     *   <li>KHÔNG có cột Mã nhân viên / Tên đăng nhập — hệ thống tự sinh.</li>
     *   <li>Các cột Vị trí công việc, Cấp bậc, Team, Kỹ năng, Loại hợp đồng, Vai
     *       trò đều có DROPDOWN lấy từ dữ liệu Admin cấu hình (sheet ẩn
     *       "Danh_muc"): Admin thêm giá trị mới thì file mẫu tải về sau đó tự có.</li>
     *   <li>Kỹ năng chọn nhiều trong một ô, cách nhau bằng dấu ";".</li>
     *   <li>Ngày bắt đầu định dạng dd/mm/yyyy.</li>
     *   <li>Sheet "Huong_dan" ghi rõ quy tắc + cách đặt tên file khi tải lên.</li>
     * </ul>
     */
    public byte[] importTemplate() {
        List<String> positions = jobPositionRepo.findByActiveTrueOrderByName().stream()
                .map(JobPosition::getName).toList();
        List<String> levels = jobLevelRepo.findAllByOrderBySortOrderAsc().stream()
                .filter(JobLevel::isActive).map(JobLevel::getName).toList();
        List<String> teams = teamRepo.findByDeletedFalseOrderByTeamName().stream()
                .map(Department::getTeamName).toList();
        List<String> skills = skillsetRepo.findByActiveTrueOrderByName().stream()
                .map(SkillSet::getName).toList();

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet data = wb.createSheet("Nhan_Vien");

            // header (in đậm)
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(bold);
            Row header = data.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(TEMPLATE_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            // dòng ví dụ (HR xoá trước khi nhập dữ liệu thật)
            Row ex = data.createRow(1);
            ex.createCell(COL_FULLNAME).setCellValue("Nguyễn Văn A");
            ex.createCell(COL_EMAIL).setCellValue("a.nguyen@company.com");
            ex.createCell(COL_PHONE).setCellValue("0900000000");
            ex.createCell(COL_POSITION).setCellValue(first(positions, "Backend Developer"));
            ex.createCell(COL_LEVEL).setCellValue(first(levels, "Junior"));
            ex.createCell(COL_TEAM).setCellValue(first(teams, "Team Alpha"));
            ex.createCell(COL_SKILLS).setCellValue(first(skills, "Java") + ";" + second(skills, "SQL"));
            ex.createCell(COL_CONTRACT).setCellValue("FullTime");
            ex.createCell(COL_ROLE).setCellValue("STAFF");
            ex.createCell(COL_START).setCellValue(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));

            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                data.setColumnWidth(i, 24 * 256);
            }

            // sheet ẩn chứa danh mục cho dropdown (mỗi cột một loại giá trị)
            Sheet lists = wb.createSheet("Danh_muc");
            writeListColumn(lists, 0, "job_position", positions);
            writeListColumn(lists, 1, "job_level", levels);
            writeListColumn(lists, 2, "team", teams);
            writeListColumn(lists, 3, "skills", skills);
            writeListColumn(lists, 4, "contract_type", CONTRACT_TYPE_LIST);
            writeListColumn(lists, 5, "system_role", ROLE_LIST);

            // gắn dropdown vào các cột dữ liệu (enforce = chặn giá trị lạ)
            addDropdown(data, COL_POSITION, 0, positions.size(), true);
            addDropdown(data, COL_LEVEL, 1, levels.size(), true);
            addDropdown(data, COL_TEAM, 2, teams.size(), true);
            // kỹ năng: dropdown gợi ý nhưng KHÔNG chặn (cho phép "Java;SQL" trong 1 ô)
            addDropdown(data, COL_SKILLS, 3, skills.size(), false);
            addDropdown(data, COL_CONTRACT, 4, CONTRACT_TYPE_LIST.size(), true);
            addDropdown(data, COL_ROLE, 5, ROLE_LIST.size(), true);

            // ẩn sheet danh mục để HR không sửa nhầm (dropdown vẫn hoạt động)
            wb.setSheetHidden(wb.getSheetIndex(lists), true);

            // sheet hướng dẫn
            buildGuideSheet(wb);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new AppException("Không tạo được file mẫu, vui lòng thử lại.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static String first(List<String> list, String fallback) {
        return list.isEmpty() ? fallback : list.get(0);
    }

    private static String second(List<String> list, String fallback) {
        return list.size() > 1 ? list.get(1) : fallback;
    }

    private static void writeListColumn(Sheet lists, int colIdx, String header, List<String> values) {
        Row h = lists.getRow(0);
        if (h == null) {
            h = lists.createRow(0);
        }
        h.createCell(colIdx).setCellValue(header);
        for (int i = 0; i < values.size(); i++) {
            Row r = lists.getRow(i + 1);
            if (r == null) {
                r = lists.createRow(i + 1);
            }
            r.createCell(colIdx).setCellValue(values.get(i));
        }
    }

    /**
     * Gắn dropdown (data validation dạng list) vào một cột dữ liệu, tham chiếu tới
     * dải giá trị ở sheet "Danh_muc". enforce=true thì Excel chặn giá trị ngoài
     * danh sách; false thì chỉ gợi ý (dùng cho kỹ năng nhập nhiều).
     */
    private static void addDropdown(Sheet dataSheet, int dataCol, int listCol, int count, boolean enforce) {
        if (count <= 0) {
            return; // không có giá trị nào -> bỏ dropdown để tránh dải rỗng
        }
        char letter = (char) ('A' + listCol);
        String ref = "Danh_muc!$" + letter + "$2:$" + letter + "$" + (count + 1);
        DataValidationHelper helper = dataSheet.getDataValidationHelper();
        DataValidationConstraint constraint = helper.createFormulaListConstraint(ref);
        // áp cho dòng 2..501 (đủ cho một đợt import lớn)
        CellRangeAddressList addr = new CellRangeAddressList(1, 500, dataCol, dataCol);
        DataValidation dv = helper.createValidation(constraint, addr);
        dv.setSuppressDropDownArrow(true); // XSSF: true để HIỆN mũi tên dropdown
        dv.setShowErrorBox(enforce);
        if (enforce) {
            dv.setErrorStyle(DataValidation.ErrorStyle.STOP);
            dv.createErrorBox("Giá trị không hợp lệ",
                    "Vui lòng chọn một giá trị có sẵn trong danh sách.");
        }
        dataSheet.addValidationData(dv);
    }

    private static void buildGuideSheet(Workbook wb) {
        Sheet guide = wb.createSheet("Huong_dan");
        String[] lines = {
            "HƯỚNG DẪN NHẬP DANH SÁCH NHÂN VIÊN",
            "",
            "1. Nhập dữ liệu ở sheet 'Nhan_Vien', bắt đầu từ dòng 2. Hãy XOÁ dòng ví dụ mẫu trước khi import.",
            "2. KHÔNG cần nhập Mã nhân viên hay Tên đăng nhập — hệ thống tự sinh sau khi import.",
            "3. Mật khẩu mặc định của mọi tài khoản mới là 123456 (nhắc nhân viên đổi lại sau lần đăng nhập đầu).",
            "4. Các cột Vị trí công việc, Cấp bậc, Team, Kỹ năng, Loại hợp đồng, Vai trò: chọn từ danh sách xổ xuống (dropdown).",
            "   Danh sách này tự cập nhật theo dữ liệu Admin cấu hình — Admin thêm giá trị mới thì tải lại file mẫu sẽ có.",
            "5. Kỹ năng: chọn NHIỀU kỹ năng trong cùng một ô, cách nhau bằng dấu chấm phẩy ';' (ví dụ: Java;SQL;React).",
            "6. Ngày bắt đầu: định dạng dd/mm/yyyy (ví dụ 31/07/2026) và không được sau ngày hôm nay.",
            "7. Email phải duy nhất. Nếu email đã tồn tại, hệ thống sẽ CẬP NHẬT nhân viên đó thay vì tạo mới.",
            "8. Vai trò hợp lệ: " + String.join(" / ", ROLE_LIST) + ".",
            "9. Loại hợp đồng hợp lệ: " + String.join(" / ", CONTRACT_TYPE_LIST) + ".",
            "",
            "ĐẶT TÊN FILE KHI TẢI LÊN:",
            "  Tên file KHÔNG quan trọng — có thể giữ nguyên tên lúc tải về (kể cả chữ 'template').",
            "  Hệ thống chỉ cần đuôi .xlsx (hoặc .csv) và đọc theo NỘI DUNG file, không đọc theo tên file.",
        };
        for (int i = 0; i < lines.length; i++) {
            guide.createRow(i).createCell(0).setCellValue(lines[i]);
        }
        guide.setColumnWidth(0, 110 * 256);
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
        Set<String> seenEmails = new HashSet<>();
        int created = 0;
        int updated = 0;

        for (int i = 0; i < rows.size(); i++) {
            int rowNo = i + 2; // dòng thật trong Excel (đã tính dòng tiêu đề)
            String[] c = rows.get(i);
            String email = get(c, COL_EMAIL);
            try {
                RowOutcome outcome = processRow(c, seenEmails, dryRun);
                if (outcome == RowOutcome.CREATED) {
                    created++;
                } else {
                    updated++;
                }
            } catch (RowException ex) {
                errors.add(StaffImportResultDto.RowError.builder()
                        .row(rowNo).employeeCode(email).error(ex.getMessage()).build());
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

    private RowOutcome processRow(String[] c, Set<String> seenEmails, boolean dryRun) {
        String fullName = get(c, COL_FULLNAME);
        String email = get(c, COL_EMAIL);
        String phone = get(c, COL_PHONE);
        String positionName = get(c, COL_POSITION);
        String levelName = get(c, COL_LEVEL);
        String teamName = get(c, COL_TEAM);
        String skillNames = get(c, COL_SKILLS);
        String contractType = get(c, COL_CONTRACT);
        String roleName = get(c, COL_ROLE);
        String startDateRaw = get(c, COL_START);

        // Required fields (UC-01 request-field rules apply to imported rows too)
        if (fullName.isBlank() || fullName.length() > 100) {
            throw new RowException("Họ tên là bắt buộc, tối đa 100 ký tự");
        }
        if (email.isBlank() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new RowException("Email không hợp lệ");
        }
        LocalDate startDate = parseFlexibleDate(startDateRaw);
        if (startDate.isAfter(LocalDate.now())) {
            throw new RowException("Ngày bắt đầu không được sau ngày hôm nay");
        }
        String contract = contractType.isBlank() ? "FullTime" : contractType;
        if (CONTRACT_TYPES.stream().noneMatch(t -> t.equalsIgnoreCase(contract))) {
            throw new RowException("contract_type không hợp lệ (FullTime/PartTime/Contractor/Intern/Freelance)");
        }
        String roleCode = roleName.isBlank() ? "STAFF" : roleName.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ROLES.contains(roleCode)) {
            throw new RowException("Vai trò không hợp lệ (STAFF/TEAM_LEAD/PROJECT_MANAGER/RESOURCE_MANAGER/HR)");
        }

        // uniqueness within the file (email là khoá định danh vì mã/username tự sinh)
        if (!seenEmails.add(email.toLowerCase(Locale.ROOT))) {
            throw new RowException("Email bị trùng trong file");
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

        // Email là khoá: đã có tài khoản với email này → CẬP NHẬT; chưa có → TẠO MỚI.
        Optional<Account> existingAccount = userRepo.findByEmailAndDeletedFalse(email);

        if (dryRun) {
            return existingAccount.isPresent() ? RowOutcome.UPDATED : RowOutcome.CREATED;
        }

        Role role = roleRepo.findByCode(roleCode)
                .orElseThrow(() -> new RowException("Vai trò " + roleCode + " chưa được cấu hình"));

        if (existingAccount.isPresent()) {
            Account account = existingAccount.get();
            Staff s = account.getStaff();
            if (s == null) {
                throw new RowException("Email này gắn với tài khoản không có hồ sơ nhân viên");
            }
            s.setFullName(fullName);
            if (!phone.isBlank()) {
                s.setPhone(phone);
            }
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

            account.setRole(role);
            account.setUpdatedAt(OffsetDateTime.now());
            userRepo.save(account);
            return RowOutcome.UPDATED;
        }

        // ── TẠO MỚI: mã nhân viên + username tự sinh (giống thêm tay) ──
        // employee_code ở DB là NOT NULL → chèn mã TẠM để lấy staffId (DB tự tăng)
        // rồi cập nhật sang mã thật theo id + vai trò.
        Staff s = Staff.builder()
                .employeeCode("TMP-" + UUID.randomUUID().toString().substring(0, 12))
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

        int seq = s.getStaffId();
        s.setEmployeeCode(uniqueEmployeeCode(role.getCode(), seq));
        s = staffRepo.save(s);

        String user = uniqueUsername(fullName, seq);
        userRepo.save(Account.builder()
                .staff(s)
                .username(user)
                .email(email)
                .passwordHash(passwordEncoder.encode(PasswordGenerator.DEFAULT_PASSWORD))
                .role(role)
                .status(HrStatus.ACCOUNT_ACTIVE)
                .build());
        return RowOutcome.CREATED;
    }

    /** Mã nhân viên tự sinh (ROLE-###), đảm bảo không trùng. */
    private String uniqueEmployeeCode(String roleCode, int seq) {
        String base = StaffAccountGenerator.employeeCode(roleCode, seq);
        String code = base;
        int n = 0;
        while (staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse(code).isPresent()) {
            code = base + "-" + (++n);
        }
        return code;
    }

    /** Tên đăng nhập tự sinh (vd quanna31), đảm bảo không trùng. */
    private String uniqueUsername(String fullName, int seq) {
        String base = StaffAccountGenerator.username(fullName, seq);
        String username = base;
        int n = 0;
        while (userRepo.findByUsernameAndDeletedFalse(username).isPresent()) {
            username = base + (++n);
        }
        return username;
    }

    private LocalDate parseFlexibleDate(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) {
            throw new RowException("Ngày bắt đầu là bắt buộc (dd/mm/yyyy)");
        }
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(v, f);
            } catch (Exception ignored) {
                // thử định dạng kế tiếp
            }
        }
        throw new RowException("start_date phải theo định dạng dd/mm/yyyy");
    }

    /**
     * Quy đổi giá trị hợp đồng trong template (FullTime/PartTime/Contractor/
     * Intern/Freelance) sang ĐÚNG giá trị mà ràng buộc DB chk_staff_contract chấp
     * nhận: FULL_TIME | PART_TIME | CONTRACTOR | INTERN | FREELANCE. Lưu sai dạng
     * (vd "FullTime") sẽ bị CHECK constraint từ chối khi insert.
     */
    private String normalizeContract(String contract) {
        String v = contract == null ? "" : contract.trim().toUpperCase(Locale.ROOT)
                .replace("-", "").replace("_", "").replace(" ", "");
        switch (v) {
            case "FULLTIME":
                return "FULL_TIME";
            case "PARTTIME":
                return "PART_TIME";
            case "CONTRACTOR":
                return "CONTRACTOR";
            case "INTERN":
            case "INTERNSHIP":
                return "INTERN";
            case "FREELANCE":
                return "FREELANCE";
            default:
                return "FULL_TIME";
        }
    }

    // ─────────────────────────── file helpers ───────────────────────────

    private static String nullSafe(String s) {
        return s != null ? s : "";
    }

    private static String get(String[] arr, int idx) {
        return idx < arr.length && arr[idx] != null ? arr[idx].trim() : "";
    }

    /**
     * Đọc một ô Excel về chuỗi. Nếu Excel đã tự nhận là NGÀY (ô căn phải, kiểu
     * date) thì DataFormatter trả về theo định dạng/locale của ô — có thể KHÔNG
     * phải dd/MM/yyyy nên parse ngày sẽ lỗi. Vì vậy với ô ngày ta quy đổi thẳng
     * sang "dd/MM/yyyy" để khớp với parseFlexibleDate; các ô còn lại đọc như văn bản.
     */
    private static String readCell(Cell cell, DataFormatter fmt) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate()
                    .format(DateTimeFormatter.ofPattern("dd/MM/uuuu"));
        }
        return fmt.formatCellValue(cell).trim();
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
        // drop the header row (first column matches template's first column)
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
                    cells[i] = readCell(row.getCell(i), fmt);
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
