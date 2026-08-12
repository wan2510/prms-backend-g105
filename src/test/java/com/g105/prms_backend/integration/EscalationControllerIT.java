package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.EscalationCase;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.EscalationCaseRepository;
import com.g105.prms_backend.repository.NotificationRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_EscalationController (UC-36/37 — trình Giám đốc quyết xung đột).
 *
 * <pre>
 *   RM trình lên       → escalation PENDING + conflict chuyển "Escalated"
 *   RM sửa lại         → chỉ khi Director CHƯA quyết
 *   Director quyết     → escalation DECIDED   (GBR-05: KHÔNG sửa lại được)
 *   RM thực thi        → escalation CLOSED    + conflict chuyển "Closed"
 * </pre>
 *
 * <p>GBR-05 là luật đáng giá nhất ở đây: quyết định của Giám đốc bất biến. Kéo
 * theo đó, nội dung escalation cũng bị khoá sau khi có quyết định — không được
 * sửa ngầm cái mà Giám đốc đã dựa vào để quyết (TC-008).</p>
 *
 * <p><b>Ghi nhận lệch (B-15):</b> service này ghi trạng thái conflict bằng
 * {@code "Escalated"} / {@code "Closed"} (chữ thường trộn hoa), trong khi
 * {@code ConflictService} dùng {@code "RAISING"} / {@code "CLOSED"} viết hoa
 * toàn bộ. Cùng một cột {@code conflict.status}, hai quy ước khác nhau —
 * TC-003 và TC-014 ghi nhận đúng giá trị hiện tại.</p>
 */
class EscalationControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/escalations";

    @Autowired
    private EscalationCaseRepository escalationRepo;

    @Autowired
    private ConflictCaseRepository conflictRepo;

    @Autowired
    private NotificationRepository notificationRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private Long vuViec(String status) {
        return conflictRepo.save(Conflict.builder()
                .staff(staffRepo.findById(1).orElseThrow())
                .conflictType("OVER_ALLOCATION")
                .status(status)
                .description("Nhan su qua tai")
                .build()).getConflictCaseId();
    }

    private String body(Long caseId) {
        return """
               {"conflictCaseId":%d,"recommendedOption":"REDUCE_ALLOCATION",
                "finalAnalysis":"Da thu giam tai nhung khong du nguoi thay the"}
               """.formatted(caseId);
    }

    /** Escalation dựng sẵn; {@code quyetDinh} khác null nghĩa là Director đã quyết. */
    private Long escalation(int rmStaffId, String status, String quyetDinh) {
        return escalationRepo.save(EscalationCase.builder()
                .conflictCase(conflictRepo.findById(vuViec("Escalated")).orElseThrow())
                .createdByRm(staffRepo.findById(rmStaffId).orElseThrow())
                .recommendedOption("REDUCE_ALLOCATION")
                .finalAnalysis("Phan tich ban dau")
                .directorDecision(quyetDinh)
                .status(status)
                .build()).getEscalationCaseId();
    }

    // ── UC-36: RM trình lên ─────────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | POST /escalations | hợp lệ → 200 + PENDING")
    void tc001_trinhLen() throws Exception {
        Long caseId = vuViec("ANALYSING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(caseId)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.conflictCaseId").value(caseId))
           .andExpect(jsonPath("$.submittedByName").value("Test Resource Manager"))
           .andExpect(jsonPath("$.affectedStaffName").value("Test Staff 01"));

        assertThat(escalationRepo.count()).isEqualTo(1);
    }

    /**
     * TC-002 — UC-36: trình lên phải báo Giám đốc ngay, không để Giám đốc tự vào
     * dò xem có việc gì cần quyết.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-002 | POST /escalations | → thông báo tới Giám đốc (FT-22)")
    void tc002_baoGiamDoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(vuViec("ANALYSING"))))
           .andExpect(status().isOk());

        // account_id của director_01 là 6 (xem seed)
        assertThat(notificationRepo.findByRecipient_UserIdOrderByCreatedAtDesc(6))
                .as("Giám đốc phải nhận thông báo khi có xung đột được đẩy lên")
                .isNotEmpty();
    }

    /**
     * TC-003 — Trình lên kéo theo đổi trạng thái vụ việc gốc. Lưu ý giá trị là
     * {@code "Escalated"} chứ không phải {@code "RAISING"} như đường
     * {@code POST /api/conflicts/{id}/close} với action ESCALATE — xem B-15.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-003 | POST /escalations | vụ việc gốc chuyển sang \"Escalated\"")
    void tc003_doiTrangThaiVuViec() throws Exception {
        Long caseId = vuViec("ANALYSING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(caseId)))
           .andExpect(status().isOk());

        assertThat(conflictRepo.findById(caseId).orElseThrow().getStatus())
                .isEqualTo("Escalated");
    }

    /** TC-004 — Input Validation. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-004 | POST /escalations | thiếu finalAnalysis → 400")
    void tc004_thieuPhanTich() throws Exception {
        Long caseId = vuViec("ANALYSING");
        String body = body(caseId).replace("\"Da thu giam tai nhung khong du nguoi thay the\"", "\"\"");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest());
    }

    /** TC-005 — Lỗi nghiệp vụ: vụ việc không tồn tại. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-005 | POST /escalations | conflictCaseId=9999 → 404")
    void tc005_vuViecKhongTonTai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(9999L)))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy vụ việc xung đột"));
    }

    /** TC-006 — Security: chỉ RM trình lên. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-006 | POST /escalations | sai role (DIRECTOR) → 403")
    void tc006_saiRoleTrinh() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(vuViec("ANALYSING"))))
           .andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /escalations | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── RM sửa lại khi Giám đốc chưa quyết ──────────────────────────────

    /** TC-008 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | PUT /escalations/{id} | Giám đốc chưa quyết → 200 + DB đổi")
    void tc008_suaKhiChuaQuyet() throws Exception {
        Long id = escalation(4, "PENDING", null);
        Long caseId = escalationRepo.findById(id).orElseThrow()
                .getConflictCase().getConflictCaseId();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"conflictCaseId":%d,"recommendedOption":"REASSIGN",
                                  "finalAnalysis":"Da tim duoc nguoi thay the"}
                                 """.formatted(caseId)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.recommendedOption").value("REASSIGN"));

        assertThat(escalationRepo.findById(id).orElseThrow().getFinalAnalysis())
                .isEqualTo("Da tim duoc nguoi thay the");
    }

    /**
     * TC-009 — GBR-05 mở rộng: Giám đốc đã quyết thì KHÓA luôn nội dung
     * escalation. Cho sửa lúc này nghĩa là sửa ngầm chính căn cứ mà Giám đốc đã
     * dựa vào để ra quyết định.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-009 | PUT /escalations/{id} | Giám đốc đã quyết → 409 (GBR-05)")
    void tc009_khoaSauKhiCoQuyetDinh() throws Exception {
        Long id = escalation(4, "DECIDED", "Dong y giam tai");
        Long caseId = escalationRepo.findById(id).orElseThrow()
                .getConflictCase().getConflictCaseId();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body(caseId)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Director đã ra quyết định — không sửa được nội dung escalation nữa (GBR-05)"));
    }

    /** TC-010 — Phạm vi dữ liệu: chỉ sửa được escalation do chính mình gửi. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | PUT /escalations/{id} | của người khác → 403")
    void tc010_cuaNguoiKhac() throws Exception {
        Long id = escalation(5, "PENDING", null); // hr_01 gửi
        Long caseId = escalationRepo.findById(id).orElseThrow()
                .getConflictCase().getConflictCaseId();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body(caseId)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn chỉ sửa được escalation do chính mình gửi"));
    }

    /**
     * TC-011 — Body dùng chung với lúc tạo nên vẫn mang {@code conflictCaseId}.
     * Đổi sang vụ việc khác phải báo lỗi rõ thay vì âm thầm bỏ qua.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | PUT /escalations/{id} | đổi sang conflict khác → 400")
    void tc011_doiVuViec() throws Exception {
        Long id = escalation(4, "PENDING", null);
        Long vuViecKhac = vuViec("ANALYSING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body(vuViecKhac)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Không đổi được conflict của escalation đã gửi — hãy tạo escalation mới."));
    }

    // ── đọc ─────────────────────────────────────────────────────────────

    /** TC-012 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-012 | GET /escalations | RM → 200")
    void tc012_danhSach() throws Exception {
        escalation(4, "PENDING", null);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-013 — Giám đốc là người quyết nên cũng phải đọc được. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-013 | GET /escalations | Director → 200")
    void tc013_directorDocDuoc() throws Exception {
        escalation(4, "PENDING", null);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-014 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-014 | GET /escalations?status=DECIDED | → 200 + lọc đúng")
    void tc014_locTheoTrangThai() throws Exception {
        escalation(4, "PENDING", null);
        escalation(4, "DECIDED", "Da quyet");

        mvc.perform(get(EP).param("status", "DECIDED"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-015 — Chi tiết. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-015 | GET /escalations/{id} | → 200 + đủ phân tích của RM")
    void tc015_chiTiet() throws Exception {
        Long id = escalation(4, "PENDING", null);

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.escalationId").value(id))
           .andExpect(jsonPath("$.finalAnalysis").value("Phan tich ban dau"))
           .andExpect(jsonPath("$.recommendedOption").value("REDUCE_ALLOCATION"));
    }

    /** TC-016 — Security: TL không tham gia luồng này. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-016 | GET /escalations | sai role (TL) → 403")
    void tc016_saiRoleDoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    // ── UC-37: Giám đốc quyết định ──────────────────────────────────────

    /** TC-017 — Happy path. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-017 | POST /escalations/{id}/decision | → 200 + DECIDED + ghi thời điểm")
    void tc017_giamDocQuyet() throws Exception {
        Long id = escalation(4, "PENDING", null);

        mvc.perform(post(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionText\":\"Giam phan bo du an B xuong 30%\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("DECIDED"))
           .andExpect(jsonPath("$.directorDecision").value("Giam phan bo du an B xuong 30%"))
           .andExpect(jsonPath("$.decidedAt").isNotEmpty());
    }

    /** TC-018 — GBR-05: quyết định là bất biến, không ghi đè được. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-018 | POST /decision | quyết định lần 2 → 409 (GBR-05)")
    void tc018_quyetDinhBatBien() throws Exception {
        Long id = escalation(4, "DECIDED", "Quyet dinh dau tien");

        mvc.perform(post(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionText\":\"Doi y roi\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Quyết định đã được ghi nhận và không thể thay đổi (GBR-05)"));
    }

    /** TC-019 — Input Validation. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-019 | POST /decision | thiếu decisionText → 400")
    void tc019_thieuNoiDungQuyetDinh() throws Exception {
        Long id = escalation(4, "PENDING", null);

        mvc.perform(post(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionText\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-020 — Security: RM trình lên nhưng không tự quyết. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-020 | POST /decision | sai role (RM) → 403")
    void tc020_rmKhongTuQuyet() throws Exception {
        Long id = escalation(4, "PENDING", null);

        mvc.perform(post(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionText\":\"Tu quyet\"}"))
           .andExpect(status().isForbidden());
    }

    /** TC-021 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-021 | POST /escalations/9999/decision | không tồn tại → 404")
    void tc021_khongTonTai() throws Exception {
        mvc.perform(post(EP + "/9999/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionText\":\"Quyet dinh\"}"))
           .andExpect(status().isNotFound());
    }

    // ── RM thực thi quyết định ──────────────────────────────────────────

    /**
     * TC-022 — Happy path: thực thi đóng cả escalation lẫn vụ việc gốc. Hai bảng
     * phải đổi trong cùng một giao dịch — nếu chỉ đóng escalation thì vụ việc treo
     * lại mãi trong danh sách của RM.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-022 | POST /escalations/{id}/implement | → 200 + CLOSED + vụ việc gốc cũng đóng")
    void tc022_thucThi() throws Exception {
        Long id = escalation(4, "DECIDED", "Giam phan bo");
        Long caseId = escalationRepo.findById(id).orElseThrow()
                .getConflictCase().getConflictCaseId();

        mvc.perform(post(EP + "/" + id + "/implement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"implementationNotes\":\"Da giam phan bo tu 01/09\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CLOSED"));

        assertThat(conflictRepo.findById(caseId).orElseThrow().getStatus())
                .as("vụ việc gốc phải đóng theo")
                .isEqualTo("Closed");
    }

    /** TC-023 — Thứ tự bắt buộc: chưa có quyết định thì chưa thực thi được. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-023 | POST /implement | Giám đốc chưa quyết → 400")
    void tc023_chuaQuyetDaThucThi() throws Exception {
        Long id = escalation(4, "PENDING", null);

        mvc.perform(post(EP + "/" + id + "/implement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"implementationNotes\":\"Lam truoc\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Director chưa ra quyết định cho vụ việc này"));
    }

    /** TC-024 — Input Validation. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-024 | POST /implement | thiếu implementationNotes → 400")
    void tc024_thieuGhiChu() throws Exception {
        Long id = escalation(4, "DECIDED", "Da quyet");

        mvc.perform(post(EP + "/" + id + "/implement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"implementationNotes\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-025 — Security: Giám đốc quyết nhưng RM mới là người thực thi. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-025 | POST /implement | sai role (DIRECTOR) → 403")
    void tc025_saiRoleThucThi() throws Exception {
        Long id = escalation(4, "DECIDED", "Da quyet");

        mvc.perform(post(EP + "/" + id + "/implement").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"implementationNotes\":\"Ghi chu\"}"))
           .andExpect(status().isForbidden());
    }
}
