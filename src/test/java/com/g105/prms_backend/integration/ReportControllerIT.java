package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Report;
import com.g105.prms_backend.model.entity.ReportType;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ReportRepository;
import com.g105.prms_backend.repository.ReportTypeRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_ReportController (BF-07/BF-09, SCR-39/40/41/42).
 *
 * <p>Seed KHÔNG có loại báo cáo nào, mà mọi báo cáo đều bắt buộc gắn một loại,
 * nên {@link #setUpLoaiBaoCao()} tạo sẵn hai loại trước mỗi test.</p>
 *
 * <p><b>Ánh xạ trạng thái dễ gây nhầm:</b> ràng buộc DB {@code chk_report_status}
 * chỉ có DRAFT|SENT|RECEIVED|ARCHIVED|DELETED — không có APPROVED/REJECTED. Nên
 * duyệt cho ra {@code RECEIVED} và từ chối cho ra {@code ARCHIVED}. Đọc mã mà
 * không biết điều này rất dễ tưởng báo cáo bị "lưu trữ nhầm" (TC-018/TC-019).</p>
 *
 * <p>Phạm vi dữ liệu theo FDS: TL thấy báo cáo của team mình, PM thấy báo cáo
 * gắn dự án mình sở hữu, RM/HR/Director thấy toàn trung tâm — và ai cũng thấy
 * báo cáo do chính mình gửi (TC-002 → TC-005).</p>
 */
class ReportControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/reports";

    @Autowired
    private ReportRepository reportRepo;

    @Autowired
    private ReportTypeRepository reportTypeRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    @BeforeEach
    void setUpLoaiBaoCao() {
        loaiBaoCao("WEEKLY", "Bao cao tuan");
        loaiBaoCao("MONTHLY", "Bao cao thang");
    }

    private ReportType loaiBaoCao(String code, String name) {
        ReportType t = new ReportType();
        t.setCode(code);
        t.setName(name);
        t.setActive(true);
        return reportTypeRepo.save(t);
    }

    private String body(String typeCode, Long projectId) {
        return """
               {"typeCode":"%s",%s"summary":"Tuan nay hoan thanh 8 task"}
               """.formatted(typeCode, projectId == null ? "" : "\"projectId\":" + projectId + ",");
    }

    /** Báo cáo dựng sẵn: do {@code senderId} gửi, gắn dự án 1 nếu {@code ganDuAn}. */
    private Long baoCao(int senderId, String status, boolean ganDuAn) {
        return reportRepo.save(Report.builder()
                .reportType(reportTypeRepo.findAll().get(0))
                .project(ganDuAn ? projectRepo.findById(1L).orElseThrow() : null)
                .senderStaff(staffRepo.findById(senderId).orElseThrow())
                .summary("Noi dung bao cao")
                .status(status)
                .build()).getReportId();
    }

    // ── SCR-39: danh sách theo phạm vi ──────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | GET /reports | RM → 200 + toàn trung tâm")
    void tc001_rmThayToanBo() throws Exception {
        baoCao(1, "SENT", false);
        baoCao(3, "SENT", false);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-002 — HR và Director xem read-only toàn trung tâm (SCR-24). */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /reports | Director → 200 + toàn trung tâm")
    void tc002_directorThayToanBo() throws Exception {
        baoCao(1, "SENT", false);
        baoCao(3, "SENT", false);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-003 — TL chỉ thấy báo cáo của nhân sự trong team mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-003 | GET /reports | TL → chỉ báo cáo của team mình")
    void tc003_tlThayTeamMinh() throws Exception {
        baoCao(1, "SENT", false); // staff_01, cùng team
        baoCao(3, "SENT", false); // pm_01, ngoài team

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].senderStaffId").value(1));
    }

    /** TC-004 — PM chỉ thấy báo cáo gắn với dự án mình sở hữu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /reports | PM → chỉ báo cáo gắn dự án mình")
    void tc004_pmThayDuAnMinh() throws Exception {
        baoCao(1, "SENT", true);  // gắn dự án của pm_01
        baoCao(8, "SENT", false); // không gắn dự án

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /**
     * TC-005 — Ngoại lệ chung cho mọi vai trò: báo cáo do CHÍNH MÌNH gửi thì luôn
     * thấy, kể cả khi nó không gắn dự án nào của mình.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | GET /reports | PM luôn thấy báo cáo do chính mình gửi")
    void tc005_luonThayCuaMinh() throws Exception {
        baoCao(3, "SENT", false); // pm_01 tự gửi, không gắn dự án

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-006 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-006 | GET /reports?status=SENT | → 200 + lọc đúng")
    void tc006_locTheoTrangThai() throws Exception {
        baoCao(1, "SENT", false);
        baoCao(1, "RECEIVED", false);

        mvc.perform(get(EP).param("status", "SENT"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-007 — Lọc theo loại báo cáo (theo mã, không phân biệt hoa thường). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-007 | GET /reports?type=weekly | → 200 + lọc đúng, không phân biệt hoa thường")
    void tc007_locTheoLoai() throws Exception {
        baoCao(1, "SENT", false); // dùng loại đầu tiên = WEEKLY

        mvc.perform(get(EP).param("type", "weekly"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(get(EP).param("type", "MONTHLY"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-008 — Lọc theo dự án. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | GET /reports?projectId=1 | → 200 + lọc đúng")
    void tc008_locTheoDuAn() throws Exception {
        baoCao(1, "SENT", true);
        baoCao(1, "SENT", false);

        mvc.perform(get(EP).param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-009 — Security: Staff không nằm trong 5 vai trò được xem. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | GET /reports | sai role (STAFF) → 403")
    void tc009_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-010 — NFR-SEC01. */
    @Test
    @DisplayName("TC-010 | GET /reports | không có phiên → 401")
    void tc010_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── SCR-42: chi tiết ────────────────────────────────────────────────

    /** TC-011 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | GET /reports/{id} | → 200 + đủ thông tin")
    void tc011_chiTiet() throws Exception {
        Long id = baoCao(1, "SENT", true);

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reportId").value(id))
           .andExpect(jsonPath("$.senderName").value("Test Staff 01"))
           .andExpect(jsonPath("$.projectName").value("Test Project Alpha"))
           .andExpect(jsonPath("$.typeName").value("Bao cao tuan"));
    }

    /** TC-012 — Phạm vi dữ liệu: chi tiết ngoài phạm vi bị chặn ở service. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-012 | GET /reports/{id} | ngoài phạm vi team → 403")
    void tc012_ngoaiPhamVi() throws Exception {
        Long id = baoCao(3, "SENT", false); // pm_01 gửi, ngoài team của tl_01

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Báo cáo này ngoài phạm vi dữ liệu của bạn"));
    }

    /** TC-013 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-013 | GET /reports/9999 | không tồn tại → 404")
    void tc013_khongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy báo cáo"));
    }

    // ── SCR-40: tạo báo cáo ─────────────────────────────────────────────

    /** TC-014 — Happy path: báo cáo mới ở trạng thái SENT (đã gửi, chờ RM duyệt). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-014 | POST /reports | hợp lệ → 200 + SENT")
    void tc014_taoBaoCao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body("WEEKLY", 1L)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SENT"))
           .andExpect(jsonPath("$.senderName").value("Test Team Lead"))
           .andExpect(jsonPath("$.type").value("WEEKLY"));

        assertThat(reportRepo.count()).isEqualTo(1);
    }

    /** TC-015 — Không gắn dự án cũng hợp lệ (báo cáo cấp team). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-015 | POST /reports | không gắn dự án → 200")
    void tc015_khongGanDuAn() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body("WEEKLY", null)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.projectId").doesNotExist());
    }

    /** TC-016 — Input Validation. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-016 | POST /reports | thiếu summary → 400")
    void tc016_thieuNoiDung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"typeCode\":\"WEEKLY\",\"summary\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-017 — Loại báo cáo phải có trong từ điển. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-017 | POST /reports | typeCode không tồn tại → 400")
    void tc017_loaiKhongTonTai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body("KHONG_CO", null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Loại báo cáo không hợp lệ"));
    }

    /** TC-018 — Dự án gắn kèm phải tồn tại. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-018 | POST /reports | projectId=9999 → 404")
    void tc018_duAnKhongTonTai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body("WEEKLY", 9999L)))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy dự án"));
    }

    /** TC-019 — Security: Director chỉ xem, không tạo báo cáo. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-019 | POST /reports | Director → 403 (chỉ xem)")
    void tc019_directorKhongTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body("WEEKLY", null)))
           .andExpect(status().isForbidden());
    }

    // ── SCR-41: sửa báo cáo ─────────────────────────────────────────────

    /** TC-020 — Happy path. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-020 | PUT /reports/{id} | báo cáo của mình còn SENT → 200 + DB đổi")
    void tc020_suaBaoCao() throws Exception {
        Long id = baoCao(2, "SENT", false); // tl_01 = staff_id 2

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"typeCode\":\"MONTHLY\",\"summary\":\"Da sua noi dung\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.type").value("MONTHLY"));

        assertThat(reportRepo.findById(id).orElseThrow().getSummary())
                .isEqualTo("Da sua noi dung");
    }

    /** TC-021 — Phạm vi dữ liệu: chỉ sửa được báo cáo do chính mình tạo. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-021 | PUT /reports/{id} | báo cáo của người khác → 403")
    void tc021_suaCuaNguoiKhac() throws Exception {
        Long id = baoCao(1, "SENT", false);

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", null)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Chỉ được sửa báo cáo do chính bạn tạo"));
    }

    /** TC-022 — RM đã xử lý thì khoá sửa. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-022 | PUT /reports/{id} | đã RECEIVED → 409")
    void tc022_suaSauKhiDaDuyet() throws Exception {
        Long id = baoCao(2, "RECEIVED", false);

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", null)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Báo cáo đã được RM xử lý, không thể sửa nữa"));
    }

    // ── RM duyệt / từ chối ──────────────────────────────────────────────

    /**
     * TC-023 — Happy path: duyệt cho ra {@code RECEIVED}, KHÔNG phải "APPROVED".
     * Ràng buộc DB {@code chk_report_status} không có giá trị APPROVED.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-023 | PATCH /{id}/review | APPROVE → 200 + RECEIVED (không phải APPROVED)")
    void tc023_duyet() throws Exception {
        Long id = baoCao(1, "SENT", false);

        mvc.perform(patch(EP + "/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"APPROVE\",\"reviewNote\":\"Day du\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("RECEIVED"))
           .andExpect(jsonPath("$.reviewedByName").value("Test Resource Manager"))
           .andExpect(jsonPath("$.reviewNote").value("Day du"));
    }

    /** TC-024 — Từ chối cho ra {@code ARCHIVED} (DB không có 'REJECTED'). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-024 | PATCH /review | REJECT → 200 + ARCHIVED (không phải REJECTED)")
    void tc024_tuChoi() throws Exception {
        Long id = baoCao(1, "SENT", false);

        mvc.perform(patch(EP + "/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REJECT\",\"reviewNote\":\"Thieu so lieu\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    /** TC-025 — Xử lý hai lần. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-025 | PATCH /review | báo cáo đã RECEIVED → 409")
    void tc025_duyetHaiLan() throws Exception {
        Long id = baoCao(1, "RECEIVED", false);

        mvc.perform(patch(EP + "/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Báo cáo đã được xử lý trước đó"));
    }

    /** TC-026 — Input Validation. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-026 | PATCH /review | action=MAYBE → 400")
    void tc026_actionKhongHopLe() throws Exception {
        Long id = baoCao(1, "SENT", false);

        mvc.perform(patch(EP + "/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-027 — Security: chỉ RM duyệt báo cáo. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-027 | PATCH /review | sai role (DIRECTOR) → 403")
    void tc027_saiRoleDuyet() throws Exception {
        Long id = baoCao(1, "SENT", false);

        mvc.perform(patch(EP + "/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"APPROVE\"}"))
           .andExpect(status().isForbidden());
    }

    /** TC-028 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-028 | PATCH /reports/9999/review | không tồn tại → 404")
    void tc028_duyetKhongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"APPROVE\"}"))
           .andExpect(status().isNotFound());
    }
}
