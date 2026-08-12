package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * L2 — sheet TC_StaffManagementController.
 *
 * <p>Bao 4 use case: UC-01 (HR quản lý hồ sơ nhân sự), UC-06 (xem danh sách —
 * SCR-06 mở đọc cho cả RM/TL), UC-13 (xuất tài khoản nhân sự mới),
 * UC-14 (nhập nhân sự từ file).</p>
 *
 * <p>Seed: 8 nhân sự (id 1..8), 1 phòng ban BE_TEAM (id=1), tất cả đều ACTIVE
 * và chưa có employee_code — nên các test tạo mới không sợ đụng mã trùng.</p>
 *
 * <p>Ba điểm phân quyền lệch nhau cố ý, phải test tách bạch:
 * đọc danh sách = HR/RM/TL; {@code /options} = CHỈ PM (kể cả HR cũng 403);
 * mọi thao tác ghi + xem chi tiết = CHỈ HR.</p>
 */
class StaffManagementControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/hr/staff";

    @Autowired
    private StaffMemberRepository staffRepo;

    @Autowired
    private UserAccountRepository accountRepo;

    /** Hồ sơ hợp lệ đầy đủ; các test lỗi chỉ việc đổi đúng một trường. */
    private String createBody(String code, String email, String username, String startDate) {
        return """
               {"fullName":"Nguyen Van Moi","employeeCode":"%s","email":"%s",
                "username":"%s","phone":"0900000001","jobPositionId":1,"jobLevelId":1,
                "skillIds":[1],"contractType":"FULL_TIME","startDate":"%s","systemRole":"STAFF"}
               """.formatted(code, email, username, startDate);
    }

    private String updateBody(String code, String email, String startDate, String endDate) {
        return """
               {"fullName":"Test Staff 01 Da Sua","employeeCode":"%s","email":"%s",
                "phone":"0900000002","jobPositionId":1,"jobLevelId":2,"skillIds":[1,2],
                "contractType":"FULL_TIME","startDate":"%s","endDate":%s,"systemRole":"STAFF"}
               """.formatted(code, email, startDate,
                             endDate == null ? "null" : "\"" + endDate + "\"");
    }

    private String homQua() {
        return LocalDate.now().minusDays(1).toString();
    }

    // ── UC-06: danh sách / tìm kiếm ─────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-001 | GET /hr/staff | HR → 200 + 8 nhân sự trong seed")
    void tc001_danhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(8));
    }

    /** TC-002 — SCR-06: RM/TL được đọc danh sách (read-only). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /hr/staff | TL đọc được (SCR-06) → 200")
    void tc002_tlDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isOk());
    }

    /** TC-003 — Security: PM không nằm trong nhóm được đọc danh sách đầy đủ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | GET /hr/staff | PM → 403 (PM chỉ được dùng /options)")
    void tc003_pmKhongDocDanhSachDayDu() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-004 — NFR-SEC01. */
    @Test
    @DisplayName("TC-004 | GET /hr/staff | không có phiên → 401")
    void tc004_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-005 — Happy path: danh sách rút gọn cho PM gán task (SCR-30). */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | GET /hr/staff/options | PM → 200 + chỉ id & fullName")
    void tc005_optionsChoPm() throws Exception {
        mvc.perform(get(EP + "/options"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(8))
           .andExpect(jsonPath("$[0].fullName").exists())
           .andExpect(jsonPath("$[0].email").doesNotExist());
    }

    /** TC-006 — Security: /options cố ý chỉ mở cho PM, HR cũng bị chặn. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-006 | GET /hr/staff/options | HR → 403 (endpoint chỉ dành cho PM)")
    void tc006_optionsChanHr() throws Exception {
        mvc.perform(get(EP + "/options")).andExpect(status().isForbidden());
    }

    /** TC-007 — Happy path: phân trang mặc định page=1, size=20. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-007 | GET /hr/staff/search | không lọc → 200 + totalElements=8, page=1")
    void tc007_timKiemMacDinh() throws Exception {
        mvc.perform(get(EP + "/search"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(8))
           .andExpect(jsonPath("$.page").value(1))
           .andExpect(jsonPath("$.content.length()").value(8));
    }

    /** TC-008 — Boundary: size nhỏ hơn tổng số → chia trang. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-008 | GET /hr/staff/search?size=3 | → 200 + 3 bản ghi, 3 trang")
    void tc008_phanTrang() throws Exception {
        mvc.perform(get(EP + "/search").param("size", "3"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(3))
           .andExpect(jsonPath("$.totalPages").value(3));
    }

    /** TC-009 — Lọc theo từ khoá tên. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-009 | GET /hr/staff/search?search=Director | → 200 + đúng 1 kết quả")
    void tc009_timTheoTen() throws Exception {
        mvc.perform(get(EP + "/search").param("search", "Director"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(1))
           .andExpect(jsonPath("$.content[0].fullName").value("Test Director"));
    }

    /** TC-010 — Lọc theo bậc: seed có 2 người JUNIOR (staff_01, staff_02). */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-010 | GET /hr/staff/search?jobLevelId=1 | → 200 + 2 người bậc Junior")
    void tc010_locTheoBac() throws Exception {
        mvc.perform(get(EP + "/search").param("jobLevelId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(2));
    }

    /** TC-011 — Happy path. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-011 | GET /hr/staff/teams | → 200 + 1 phòng ban BE_TEAM")
    void tc011_danhSachTeam() throws Exception {
        mvc.perform(get(EP + "/teams"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].name").value("Backend Team"));
    }

    // ── SCR-07: chi tiết hồ sơ ──────────────────────────────────────────

    /** TC-012 — Happy path. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-012 | GET /hr/staff/1 | → 200 + đủ hồ sơ + username tài khoản")
    void tc012_chiTiet() throws Exception {
        mvc.perform(get(EP + "/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.fullName").value("Test Staff 01"))
           .andExpect(jsonPath("$.username").value("staff_01"))
           .andExpect(jsonPath("$.status").value("active"));
    }

    /** TC-013 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-013 | GET /hr/staff/9999 | không tồn tại → 404")
    void tc013_chiTietKhongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy nhân viên"));
    }

    /** TC-014 — Security: chi tiết hẹp hơn danh sách, TL đọc list được nhưng detail thì không. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-014 | GET /hr/staff/1 | TL → 403 (chi tiết chỉ HR)")
    void tc014_chiTietSaiRole() throws Exception {
        mvc.perform(get(EP + "/1")).andExpect(status().isForbidden());
    }

    // ── UC-01: tạo hồ sơ ────────────────────────────────────────────────

    /** TC-015 — Happy path: tạo hồ sơ kèm tài khoản + mật khẩu tạm trả về đúng 1 lần. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-015 | POST /hr/staff | hợp lệ → 201 + có mật khẩu tạm + DB có 9 nhân sự")
    void tc015_taoHoSo() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-100", "moi@prms.test", "moi_01", homQua())))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.employeeCode").value("EMP-100"))
           .andExpect(jsonPath("$.status").value("active"))
           .andExpect(jsonPath("$.temporaryPassword").isNotEmpty());

        assertThat(staffRepo.count()).isEqualTo(9);
        assertThat(accountRepo.findByUsernameAndDeletedFalse("moi_01")).isPresent();
    }

    /** TC-016 — Input Validation: thiếu họ tên. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-016 | POST /hr/staff | fullName rỗng → 400")
    void tc016_thieuHoTen() throws Exception {
        String body = createBody("EMP-101", "moi2@prms.test", "moi_02", homQua())
                .replace("\"Nguyen Van Moi\"", "\"\"");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.fullName").value("Họ tên là bắt buộc"));
    }

    /** TC-017 — Input Validation: email sai định dạng. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-017 | POST /hr/staff | email sai định dạng → 400")
    void tc017_emailSai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-102", "khong-phai-email", "moi_03", homQua())))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.email").value("Email không hợp lệ"));
    }

    /** TC-018 — Input Validation: ngày bắt đầu ở tương lai (@PastOrPresent). */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-018 | POST /hr/staff | startDate ở tương lai → 400")
    void tc018_ngayBatDauTuongLai() throws Exception {
        String maiSau = LocalDate.now().plusDays(1).toString();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-103", "moi4@prms.test", "moi_04", maiSau)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.startDate").value("Ngày bắt đầu không được sau ngày hôm nay"));
    }

    /** TC-019 — UC-01 BR-02: bắt buộc tối thiểu 1 kỹ năng. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-019 | POST /hr/staff | skillIds rỗng → 400 (BR-02)")
    void tc019_khongCoKyNang() throws Exception {
        String body = createBody("EMP-104", "moi5@prms.test", "moi_05", homQua())
                .replace("\"skillIds\":[1]", "\"skillIds\":[]");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.skillIds").value("Chọn ít nhất một kỹ năng"));
    }

    /** TC-020 — UC-01 AF-02: tên đăng nhập đã tồn tại. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-020 | POST /hr/staff | username trùng staff_01 → 409 + không tạo thêm")
    void tc020_usernameTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-105", "moi6@prms.test", "staff_01", homQua())))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("This employee code or email is already in use."));

        assertThat(staffRepo.count()).isEqualTo(8);
    }

    /** TC-021 — UC-01 AF-02: email đã tồn tại. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-021 | POST /hr/staff | email trùng staff01@prms.test → 409")
    void tc021_emailTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-106", "staff01@prms.test", "moi_07", homQua())))
           .andExpect(status().isConflict());
    }

    /** TC-022 — Tham chiếu danh mục không tồn tại. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-022 | POST /hr/staff | jobLevelId=9999 → 404 Không tìm thấy level")
    void tc022_bacKhongTonTai() throws Exception {
        String body = createBody("EMP-107", "moi8@prms.test", "moi_08", homQua())
                .replace("\"jobLevelId\":1", "\"jobLevelId\":9999");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy level"));
    }

    /** TC-023 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-023 | POST /hr/staff | sai role (RM) → 403")
    void tc023_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("EMP-108", "moi9@prms.test", "moi_09", homQua())))
           .andExpect(status().isForbidden());
    }

    // ── UC-01: cập nhật hồ sơ ───────────────────────────────────────────

    /** TC-024 — Happy path: đổi tên + bậc + kỹ năng. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-024 | PUT /hr/staff/1 | hợp lệ → 200 + DB đổi tên, bậc, 2 kỹ năng")
    void tc024_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("EMP-001", "staff01@prms.test", homQua(), null)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.jobLevelId").value(2))
           .andExpect(jsonPath("$.skillIds.length()").value(2));

        var staff = staffRepo.findById(1).orElseThrow();
        assertThat(staff.getFullName()).isEqualTo("Test Staff 01 Da Sua");
        assertThat(staff.getEmployeeCode()).isEqualTo("EMP-001");
    }

    /** TC-025 — Lỗi nghiệp vụ: ngày kết thúc sớm hơn ngày bắt đầu. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-025 | PUT /hr/staff/1 | endDate < startDate → 400")
    void tc025_ngayKetThucSai() throws Exception {
        String batDau = LocalDate.now().minusDays(10).toString();
        String ketThuc = LocalDate.now().minusDays(20).toString();

        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("EMP-001", "staff01@prms.test", batDau, ketThuc)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày kết thúc phải sau ngày bắt đầu"));
    }

    /** TC-026 — Lỗi nghiệp vụ: email đã thuộc về nhân viên khác. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-026 | PUT /hr/staff/1 | email của staff_02 → 409")
    void tc026_emailCuaNguoiKhac() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("EMP-001", "staff02@prms.test", homQua(), null)))
           .andExpect(status().isConflict());
    }

    /** TC-027 — Lỗi nghiệp vụ: mã vai trò không có trong bảng role. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-027 | PUT /hr/staff/1 | systemRole không tồn tại → 400")
    void tc027_vaiTroKhongHopLe() throws Exception {
        String body = updateBody("EMP-001", "staff01@prms.test", homQua(), null)
                .replace("\"systemRole\":\"STAFF\"", "\"systemRole\":\"SUPERMAN\"");

        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Vai trò không hợp lệ: SUPERMAN"));
    }

    /** TC-028 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-028 | PUT /hr/staff/9999 | không tồn tại → 404")
    void tc028_capNhatKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("EMP-999", "x@prms.test", homQua(), null)))
           .andExpect(status().isNotFound());
    }

    // ── UC-01: bật/tắt trạng thái ───────────────────────────────────────

    /**
     * TC-029 — Happy path: vô hiệu hoá hồ sơ thì tài khoản đăng nhập cũng bị
     * khoá theo. Đây là điểm chỉ integration test bắt được: hai bảng khác nhau
     * (staff + account) phải đổi trong cùng một giao dịch.
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-029 | PATCH /hr/staff/8/toggle-status | → 200 + staff inactive + account bị vô hiệu")
    void tc029_voHieuHoa() throws Exception {
        mvc.perform(patch(EP + "/8/toggle-status"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("inactive"));

        assertThat(accountRepo.findByUsernameAndDeletedFalse("staff_02").orElseThrow().getStatus())
                .isNotEqualTo("ACTIVE");
    }

    /** TC-030 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-030 | PATCH /hr/staff/9999/toggle-status | không tồn tại → 404")
    void tc030_toggleKhongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/toggle-status")).andExpect(status().isNotFound());
    }

    // ── UC-13: xuất tài khoản nhân sự mới ───────────────────────────────

    /** TC-031 — Happy path: seed tạo tài khoản hôm nay nên khoảng hôm nay có dữ liệu. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-031 | GET /hr/staff/export?format=csv | → 200 + file CSV đính kèm")
    void tc031_xuatFile() throws Exception {
        String homNay = LocalDate.now().toString();

        mvc.perform(get(EP + "/export")
                        .param("from", homNay).param("to", homNay).param("format", "csv"))
           .andExpect(status().isOk())
           .andExpect(content().contentTypeCompatibleWith("text/csv"));
    }

    /**
     * TC-032 — Thiếu tham số bắt buộc. Đây chính là nhóm lỗi đã phát hiện khi
     * chạy test lần đầu: trước khi bổ sung handler, thiếu @RequestParam trả 500.
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-032 | GET /hr/staff/export | thiếu from/to → 400 (không phải 500)")
    void tc032_thieuThamSo() throws Exception {
        mvc.perform(get(EP + "/export")).andExpect(status().isBadRequest());
    }

    /** TC-033 — Lỗi nghiệp vụ: khoảng ngày ngược. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-033 | GET /hr/staff/export | to < from → 400")
    void tc033_khoangNgayNguoc() throws Exception {
        mvc.perform(get(EP + "/export")
                        .param("from", "2026-01-31").param("to", "2026-01-01"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("From date must not be later than To date"));
    }

    /** TC-034 — UC-13 AF-01: không có nhân sự nào trong kỳ thì không xuất file. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-034 | GET /hr/staff/export | kỳ không có ai → 404")
    void tc034_kyRong() throws Exception {
        mvc.perform(get(EP + "/export")
                        .param("from", "2000-01-01").param("to", "2000-01-31"))
           .andExpect(status().isNotFound());
    }

    // ── UC-14: nhập nhân sự từ file ─────────────────────────────────────

    /** TC-035 — Happy path: tải file mẫu. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-035 | GET /hr/staff/import/template | → 200 + CSV có đủ cột mẫu")
    void tc035_fileMau() throws Exception {
        mvc.perform(get(EP + "/import/template"))
           .andExpect(status().isOk())
           .andExpect(content().string(org.hamcrest.Matchers.containsString("employee_code")));
    }

    /**
     * TC-036 — UC-14 bước 4: dryRun chỉ kiểm tra, KHÔNG ghi dữ liệu. Khẳng định
     * quan trọng nhất ở đây là số nhân sự trong DB vẫn giữ nguyên 8.
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-036 | POST /hr/staff/import?dryRun=true | 1 dòng hợp lệ → 200 + DB KHÔNG đổi")
    void tc036_nhapThu() throws Exception {
        mvc.perform(multipart(EP + "/import").file(csv(dongHopLe())).param("dryRun", "true"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.dryRun").value(true))
           .andExpect(jsonPath("$.totalRows").value(1))
           .andExpect(jsonPath("$.createdCount").value(1))
           .andExpect(jsonPath("$.failedCount").value(0));

        assertThat(staffRepo.count()).as("dryRun không được ghi dữ liệu").isEqualTo(8);
    }

    /** TC-037 — Happy path: nhập thật thì DB tăng thêm 1. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-037 | POST /hr/staff/import | nhập thật → 200 + DB có 9 nhân sự")
    void tc037_nhapThat() throws Exception {
        mvc.perform(multipart(EP + "/import").file(csv(dongHopLe())))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.createdCount").value(1))
           .andExpect(jsonPath("$.importBatchId").isNotEmpty());

        assertThat(staffRepo.count()).isEqualTo(9);
    }

    /** TC-038 — UC-14: dòng sai được gom vào danh sách lỗi thay vì làm hỏng cả lần nhập. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-038 | POST /hr/staff/import | 1 dòng đúng + 1 dòng sai → 200 + 1 created, 1 failed")
    void tc038_dongLoiRiengLe() throws Exception {
        String noiDung = dongHopLe()
                + "EMP-201,Nguyen Van Sai,email-hong,nv.sai,,,Developer,Junior,Java,FullTime,"
                + LocalDate.now() + "\n";

        mvc.perform(multipart(EP + "/import").file(csv(noiDung)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalRows").value(2))
           .andExpect(jsonPath("$.createdCount").value(1))
           .andExpect(jsonPath("$.failedCount").value(1))
           .andExpect(jsonPath("$.errors[0].row").value(2));
    }

    /** TC-039 — Lỗi nghiệp vụ: sai định dạng file. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-039 | POST /hr/staff/import | file .txt → 400")
    void tc039_saiDinhDangFile() throws Exception {
        var file = new MockMultipartFile("file", "danh-sach.txt", "text/plain",
                "noi dung bat ky".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart(EP + "/import").file(file))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Unsupported file format. Please use the provided template."));
    }

    /** TC-040 — Boundary: file chỉ có dòng tiêu đề. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-040 | POST /hr/staff/import | chỉ có header → 400")
    void tc040_fileRong() throws Exception {
        mvc.perform(multipart(EP + "/import").file(csv(HEADER)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("File không có dòng dữ liệu nào"));
    }

    /** TC-041 — Thiếu phần "file" trong multipart → 400 (cùng nhóm lỗi với TC-032). */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-041 | POST /hr/staff/import | thiếu phần file → 400")
    void tc041_thieuFile() throws Exception {
        mvc.perform(multipart(EP + "/import")).andExpect(status().isBadRequest());
    }

    /** TC-042 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-042 | POST /hr/staff/import | sai role (DIRECTOR) → 403")
    void tc042_saiRoleNhap() throws Exception {
        mvc.perform(multipart(EP + "/import").file(csv(dongHopLe())))
           .andExpect(status().isForbidden());
    }

    // ── helper cho file import ──────────────────────────────────────────

    private static final String HEADER =
            "employee_code,full_name,email,username,phone,team,job_position,"
            + "job_level,skills,contract_type,start_date\n";

    /** Một dòng hợp lệ: tên danh mục phải khớp CHÍNH XÁC với seed (Developer/Junior/Java). */
    private String dongHopLe() {
        return HEADER
                + "EMP-200,Nguyen Van Nhap,nhap@prms.test,nv.nhap,0900000009,Backend Team,"
                + "Developer,Junior,Java,FullTime," + LocalDate.now() + "\n";
    }

    private MockMultipartFile csv(String noiDung) {
        return new MockMultipartFile("file", "danh-sach.csv", "text/csv",
                noiDung.getBytes(StandardCharsets.UTF_8));
    }
}
