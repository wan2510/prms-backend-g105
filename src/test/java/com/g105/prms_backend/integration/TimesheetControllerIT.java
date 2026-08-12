package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.model.entity.Timesheet;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TimesheetRepository;

/**
 * L2 — sheet TC_TimesheetController (BF-07, FT-32/33/46/47).
 *
 * <p>Điều kiện tiên quyết của cả module: Staff CHỈ ghi giờ cho dự án mình có
 * phân công. Seed không có phân công nào, nên hầu hết test phải gọi
 * {@link #phanCong()} trước — chính điều đó cũng là nội dung của TC-005.</p>
 *
 * <p>Một endpoint, hai phạm vi duyệt: {@code GET /review} và
 * {@code PATCH /{id}/decision} suy phạm vi từ VAI TRÒ của người gọi — PM duyệt
 * theo dự án mình sở hữu, TL duyệt theo team mình phụ trách. Cùng một bản ghi
 * timesheet có thể đến tay cả hai người theo hai đường khác nhau (TC-014/TC-015).</p>
 */
class TimesheetControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/timesheets";
    private static final String NGAY = "2026-03-02";

    @Autowired
    private TimesheetRepository timesheetRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String body(long projectId, String ngay, String gio) {
        return """
               {"projectId":%d,"workDate":"%s","loggedHours":%s,"note":"Lam viec"}
               """.formatted(projectId, ngay, gio);
    }

    /** staff_01 được phân công vào dự án 1 — điều kiện để ghi được timesheet. */
    private void phanCong() {
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(1).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationPercent(new BigDecimal("50.00"))
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .status("ACTIVE")
                .deleted(false)
                .build());
    }

    /** Bản ghi timesheet của staff_01 ở trạng thái chỉ định. */
    private Long timesheet(String status) {
        return timesheetRepo.save(Timesheet.builder()
                .staff(staffRepo.findById(1).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .workDate(LocalDate.of(2026, 3, 2))
                .loggedHours(new BigDecimal("8.00"))
                .status(status)
                .deleted(false)
                .build()).getTimesheetId();
    }

    // ── Staff ghi giờ ───────────────────────────────────────────────────

    /** TC-001 — Happy path: bản ghi mới luôn ở SUBMITTED (chờ duyệt). */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | POST /timesheets | hợp lệ → 201 + status SUBMITTED")
    void tc001_ghiGio() throws Exception {
        phanCong();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "8")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("SUBMITTED"))
           .andExpect(jsonPath("$.loggedHours").value(8))
           .andExpect(jsonPath("$.staffId").value(1));

        assertThat(timesheetRepo.count()).isEqualTo(1);
    }

    /** TC-002 — Input Validation: số giờ phải lớn hơn 0. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-002 | POST /timesheets | loggedHours = 0 → 400")
    void tc002_gioBangKhong() throws Exception {
        phanCong();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "0")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.loggedHours").value("Số giờ phải lớn hơn 0"));
    }

    /** TC-003 — Boundary: 24 giờ là mức trần được chấp nhận. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-003 | POST /timesheets | loggedHours = 24 → 201 (đúng trần)")
    void tc003_duMucTran() throws Exception {
        phanCong();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "24")))
           .andExpect(status().isCreated());
    }

    /** TC-004 — Boundary: vượt trần 24 giờ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-004 | POST /timesheets | loggedHours = 24.5 → 400")
    void tc004_vuotMucTran() throws Exception {
        phanCong();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "24.5")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.loggedHours").value("Số giờ không vượt quá 24"));
    }

    /** TC-005 — Điều kiện tiên quyết: chưa có phân công thì không ghi được. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-005 | POST /timesheets | chưa được phân công vào dự án → 403")
    void tc005_chuaDuocPhanCong() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "8")))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message")
                   .value("Bạn chưa được phân công vào dự án này nên không thể ghi timesheet."));
    }

    /** TC-006 — GBR: mỗi nhân sự chỉ có 1 bản ghi cho mỗi dự án mỗi ngày. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-006 | POST /timesheets | trùng ngày + dự án → 409")
    void tc006_trungNgay() throws Exception {
        phanCong();
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "8")))
           .andExpect(status().isCreated());

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "4")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Đã có timesheet cho dự án này trong ngày " + NGAY));
    }

    /** TC-007 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-007 | POST /timesheets | dự án không tồn tại → 404")
    void tc007_duAnKhongTonTai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(9999, NGAY, "8")))
           .andExpect(status().isNotFound());
    }

    /** TC-008 — Security: chỉ Staff ghi được timesheet. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | POST /timesheets | sai role (PM) → 403")
    void tc008_saiRoleGhi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "8")))
           .andExpect(status().isForbidden());
    }

    /** TC-009 — NFR-SEC01. */
    @Test
    @DisplayName("TC-009 | POST /timesheets | không có phiên → 401")
    void tc009_chuaDangNhap() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, NGAY, "8")))
           .andExpect(status().isUnauthorized());
    }

    // ── Staff xem / xoá ─────────────────────────────────────────────────

    /** TC-010 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-010 | GET /timesheets/mine | → 200 + bản ghi của chính mình")
    void tc010_xemCuaToi() throws Exception {
        timesheet("SUBMITTED");

        mvc.perform(get(EP + "/mine"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /** TC-011 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | GET /timesheets/mine?status=APPROVED | → 200 + lọc đúng")
    void tc011_locTheoTrangThai() throws Exception {
        timesheet("SUBMITTED");

        mvc.perform(get(EP + "/mine").param("status", "APPROVED"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-012 — Dropdown dự án được phép ghi giờ = dự án có phân công. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-012 | GET /timesheets/my-projects | có phân công → 200 + 1 dự án")
    void tc012_duAnDuocGhi() throws Exception {
        phanCong();

        mvc.perform(get(EP + "/my-projects"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].projectName").value("Test Project Alpha"));
    }

    /** TC-013 — Happy path: xoá bản ghi còn chờ duyệt (xoá mềm). */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-013 | DELETE /timesheets/{id} | đang SUBMITTED → 204 + xoá mềm")
    void tc013_xoaBanGhiChoDuyet() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(delete(EP + "/" + id)).andExpect(status().isNoContent());

        assertThat(timesheetRepo.findById(id).orElseThrow().isDeleted()).isTrue();
    }

    /** TC-014 — GBR-07: bản ghi đã duyệt thì không xoá được nữa. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | DELETE /timesheets/{id} | đã APPROVED → 409 (GBR-07)")
    void tc014_khongXoaDuocBanGhiDaDuyet() throws Exception {
        Long id = timesheet("APPROVED");

        mvc.perform(delete(EP + "/" + id))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Chỉ xoá được timesheet đang chờ duyệt"));
    }

    /** TC-015 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-015 | DELETE /timesheets/9999 | không tồn tại → 404")
    void tc015_xoaKhongTonTai() throws Exception {
        mvc.perform(delete(EP + "/9999")).andExpect(status().isNotFound());
    }

    // ── Người duyệt: PM theo dự án, TL theo team ────────────────────────

    /**
     * TC-016 — Cùng một bản ghi, PM nhìn thấy nó vì sở hữu DỰ ÁN chứa nó.
     * Phạm vi được suy từ vai trò của người gọi, không truyền qua tham số.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-016 | GET /timesheets/review | PM thấy theo phạm vi DỰ ÁN → 200 + 1")
    void tc016_pmDuyetTheoDuAn() throws Exception {
        timesheet("SUBMITTED");

        mvc.perform(get(EP + "/review"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-017 — Cũng bản ghi đó, TL nhìn thấy vì sở hữu TEAM của nhân sự. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-017 | GET /timesheets/review | TL thấy theo phạm vi TEAM → 200 + 1")
    void tc017_tlDuyetTheoTeam() throws Exception {
        timesheet("SUBMITTED");

        mvc.perform(get(EP + "/review"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-018 — Security: Staff không vào được màn duyệt. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-018 | GET /timesheets/review | sai role (STAFF) → 403")
    void tc018_staffKhongDuyet() throws Exception {
        mvc.perform(get(EP + "/review")).andExpect(status().isForbidden());
    }

    /** TC-019 — Happy path: PM duyệt. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | PATCH /timesheets/{id}/decision | APPROVE → 200 + APPROVED + ghi người duyệt")
    void tc019_duyet() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("APPROVED"))
           .andExpect(jsonPath("$.reviewedByName").value("Test Project Manager"))
           .andExpect(jsonPath("$.rejectReason").doesNotExist());
    }

    /** TC-020 — Happy path: từ chối kèm lý do. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-020 | PATCH /decision | REJECT có lý do → 200 + REJECTED + lưu lý do")
    void tc020_tuChoi() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"rejectReason\":\"Gio khong khop task\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("REJECTED"))
           .andExpect(jsonPath("$.rejectReason").value("Gio khong khop task"));
    }

    /** TC-021 — Lỗi nghiệp vụ: từ chối mà không nêu lý do. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-021 | PATCH /decision | REJECT thiếu lý do → 400")
    void tc021_tuChoiThieuLyDo() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Cần nhập lý do khi từ chối"));
    }

    /** TC-022 — Input Validation: thiếu decision. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-022 | PATCH /decision | thiếu decision → 400")
    void tc022_thieuDecision() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision")
                   .value("decision là bắt buộc (APPROVE/REJECT)"));
    }

    /** TC-023 — Input Validation: decision ngoài bộ giá trị. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-023 | PATCH /decision | decision=MAYBE → 400")
    void tc023_decisionKhongHopLe() throws Exception {
        Long id = timesheet("SUBMITTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("decision không hợp lệ (APPROVE/REJECT)"));
    }

    /** TC-024 — GBR-07: đã xử lý rồi thì không duyệt lại. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-024 | PATCH /decision | bản ghi đã APPROVED → 409")
    void tc024_duyetLai() throws Exception {
        Long id = timesheet("APPROVED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Timesheet này đã được xử lý"));
    }

    /** TC-025 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-025 | PATCH /timesheets/9999/decision | không tồn tại → 404")
    void tc025_duyetKhongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isNotFound());
    }

    /** TC-026 — NFR-SEC01. */
    @Test
    @DisplayName("TC-026 | PATCH /timesheets/1/decision | không có phiên → 401")
    void tc026_duyetChuaDangNhap() throws Exception {
        mvc.perform(patch(EP + "/1/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isUnauthorized());
    }
}
