package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_SkillRequestController (UC-05, SCR-08/09 — yêu cầu cập nhật kỹ năng).
 *
 * <p><b>Trạng thái dùng chung giá trị:</b> {@code SKILL_REQ_SCHEDULED} và
 * {@code SKILL_REQ_REVIEWED} cùng bằng chuỗi {@code "TESTING"}. Phân biệt "mới
 * lên lịch" với "đã có kết quả" dựa vào {@code assessedAt} có null hay không —
 * TC-021/TC-022 kiểm đúng cặp này.</p>
 *
 * <p><b>Điểm cần chốt nghiệp vụ (CLAUDE.md mục C.4, SCR-09):</b> HR quyết định
 * được ngay từ PENDING, tức bỏ qua bước TL đánh giá mà docs coi là bắt buộc.
 * TC-019 ghi nhận hành vi hiện tại; nếu chốt là phải qua TL thì test đó đổi
 * thành kỳ vọng 409.</p>
 *
 * <p>Ghi nhận lệch: {@code GET /{id}} không kiểm tra phạm vi — xem TC-009.</p>
 */
class SkillRequestControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/skill-requests";

    @Autowired
    private SkillUpdateRequestRepository requestRepo;

    @Autowired
    private SkillsetRepository skillsetRepo;

    @Autowired
    private JobLevelRepository jobLevelRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String body(int skillsetId, int levelId) {
        return """
               {"skillsetId":%d,"requestedLevelId":%d,
                "justification":"Da lam 2 du an Java","evidence":"Chung chi OCA"}
               """.formatted(skillsetId, levelId);
    }

    /** Yêu cầu dựng sẵn ở trạng thái chỉ định. */
    private Long yeuCau(int staffId, int skillsetId, String status) {
        return yeuCau(staffId, skillsetId, status, null);
    }

    private Long yeuCau(int staffId, int skillsetId, String status, OffsetDateTime assessedAt) {
        return requestRepo.save(SkillUpdateRequest.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .skillset(skillsetRepo.findById(skillsetId).orElseThrow())
                .requestedLevel(jobLevelRepo.findById(2).orElseThrow())
                .justification("Ly do kiem thu")
                .status(status)
                .assessedAt(assessedAt)
                .deleted(false)
                .build()).getSkillRequestId();
    }

    // ── danh sách: 3 vai trò, 3 phạm vi ─────────────────────────────────

    /** TC-001 — Staff chỉ thấy yêu cầu của chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /skill-requests | Staff → 200 + chỉ yêu cầu của mình")
    void tc001_staffThayCuaMinh() throws Exception {
        yeuCau(1, 1, "PENDING");
        yeuCau(8, 1, "PENDING");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /** TC-002 — TL thấy yêu cầu của cả team mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /skill-requests | TL → 200 + yêu cầu của cả team")
    void tc002_tlThayCuaTeam() throws Exception {
        yeuCau(1, 1, "PENDING");
        yeuCau(8, 1, "PENDING");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-003 — HR thấy toàn trung tâm, kể cả người ngoài mọi team. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-003 | GET /skill-requests | HR → 200 + toàn trung tâm")
    void tc003_hrThayToanBo() throws Exception {
        yeuCau(1, 1, "PENDING");
        yeuCau(3, 1, "PENDING"); // pm_01, ngoài team

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-004 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-004 | GET /skill-requests?status=PENDING | → 200 + lọc đúng")
    void tc004_locTheoTrangThai() throws Exception {
        yeuCau(1, 1, "PENDING");
        yeuCau(8, 1, "PASSED");

        mvc.perform(get(EP).param("status", "PENDING"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-005 — Lọc theo nhân sự. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-005 | GET /skill-requests?staffId=8 | → 200 + đúng 1 người")
    void tc005_locTheoNhanSu() throws Exception {
        yeuCau(1, 1, "PENDING");
        yeuCau(8, 1, "PENDING");

        mvc.perform(get(EP).param("staffId", "8"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(8));
    }

    /** TC-006 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /skill-requests | sai role (PM) → 403")
    void tc006_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /skill-requests | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-008 — Happy path: chi tiết. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-008 | GET /skill-requests/{id} | → 200 + đủ thông tin")
    void tc008_chiTiet() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.skillName").value("Java"))
           .andExpect(jsonPath("$.status").value("PENDING"));
    }

    /**
     * TC-009 — <b>LỆCH (B-13).</b> {@code detail(id)} không kiểm tra phạm vi: chỉ
     * cần đúng vai trò là đọc được yêu cầu của BẤT KỲ ai. Ở đây staff_01 đọc trọn
     * yêu cầu của staff_02 — trong khi endpoint danh sách đã lọc rất chặt.
     *
     * <p>Test khẳng định hành vi HIỆN TẠI (200). Sửa xong sẽ đỏ, lúc đó đổi kỳ
     * vọng thành 403.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | GET /skill-requests/{id} | LỆCH: đọc được yêu cầu của người khác (B-13)")
    void tc009_docDuocYeuCauNguoiKhac() throws Exception {
        Long id = yeuCau(8, 1, "PENDING");

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(8));
    }

    /** TC-010 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-010 | GET /skill-requests/9999 | không tồn tại → 404")
    void tc010_khongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy yêu cầu cập nhật kỹ năng"));
    }

    // ── Staff nộp yêu cầu ───────────────────────────────────────────────

    /** TC-011 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | POST /skill-requests | hợp lệ → 201 + PENDING")
    void tc011_nopYeuCau() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.skillName").value("Java"))
           .andExpect(jsonPath("$.requestedLevelName").value("Senior"));

        assertThat(requestRepo.count()).isEqualTo(1);
    }

    /** TC-012 — Input Validation: thiếu lý do. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-012 | POST /skill-requests | thiếu lý do → 400")
    void tc012_thieuLyDo() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillsetId\":1,\"requestedLevelId\":2,\"justification\":\"\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.justification").value("Lý do là bắt buộc"));
    }

    /** TC-013 — Input Validation: thiếu level mong muốn. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-013 | POST /skill-requests | thiếu requestedLevelId → 400")
    void tc013_thieuLevel() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillsetId\":1,\"justification\":\"Ly do\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.requestedLevelId")
                   .value("Chọn level mong muốn cho yêu cầu nâng kỹ năng"));
    }

    /** TC-014 — Kỹ năng không tồn tại. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | POST /skill-requests | skillsetId=9999 → 404")
    void tc014_kyNangKhongTonTai() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(9999, 2)))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy kỹ năng"));
    }

    /**
     * TC-015 — Kỹ năng đã bị Admin tắt trong từ điển thì không xin nâng được nữa.
     * Đây là mối nối giữa module từ điển và module này.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-015 | POST /skill-requests | kỹ năng đã bị tắt → 400")
    void tc015_kyNangDaTat() throws Exception {
        var java = skillsetRepo.findById(1).orElseThrow();
        java.setActive(false);
        skillsetRepo.save(java);

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Kỹ năng này không còn hoạt động trong từ điển"));
    }

    /** TC-016 — Mỗi kỹ năng chỉ được có một yêu cầu đang mở. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-016 | POST /skill-requests | đã có yêu cầu mở cho kỹ năng này → 409")
    void tc016_trungYeuCauMo() throws Exception {
        yeuCau(1, 1, "PENDING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Bạn đã có một yêu cầu đang chờ xử lý cho kỹ năng này."));
    }

    /** TC-017 — Kỹ năng KHÁC thì vẫn nộp được song song. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-017 | POST /skill-requests | kỹ năng khác → 201 (không bị chặn)")
    void tc017_kyNangKhacVanNopDuoc() throws Exception {
        yeuCau(1, 1, "PENDING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(2, 2)))
           .andExpect(status().isCreated());
    }

    /** TC-018 — Security: chỉ Staff nộp. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-018 | POST /skill-requests | sai role (HR) → 403")
    void tc018_saiRoleNop() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isForbidden());
    }

    // ── Staff sửa / huỷ ─────────────────────────────────────────────────

    /** TC-019 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-019 | PUT /skill-requests/{id} | đang PENDING → 200 + DB đổi")
    void tc019_sua() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(2, 2)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.skillName").value("React"));

        assertThat(requestRepo.findById(id).orElseThrow().getSkillset().getSkillsetId())
                .isEqualTo(2);
    }

    /** TC-020 — Đổi sang kỹ năng đã có yêu cầu mở khác. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-020 | PUT /skill-requests/{id} | đổi sang kỹ năng đã có yêu cầu mở → 409")
    void tc020_doiSangKyNangDaCo() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");
        yeuCau(1, 2, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(2, 2)))
           .andExpect(status().isConflict());
    }

    /** TC-021 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-021 | PUT /skill-requests/{id} | yêu cầu của người khác → 403")
    void tc021_suaCuaNguoiKhac() throws Exception {
        Long id = yeuCau(8, 1, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn chỉ có thể sửa yêu cầu của chính mình"));
    }

    /** TC-022 — TL đã lên lịch đánh giá thì khoá sửa. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-022 | PUT /skill-requests/{id} | đã TESTING → 409")
    void tc022_suaKhiDaLenLich() throws Exception {
        Long id = yeuCau(1, 1, "TESTING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(1, 2)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ sửa được yêu cầu đang chờ lên lịch đánh giá (PENDING)"));
    }

    /** TC-023 — Happy path: huỷ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-023 | PATCH /skill-requests/{id}/cancel | → 200 + CANCELLED")
    void tc023_huy() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/cancel"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    /** TC-024 — Huỷ khi đã lên lịch đánh giá. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-024 | PATCH /cancel | đã TESTING → 409")
    void tc024_huyKhiDaLenLich() throws Exception {
        Long id = yeuCau(1, 1, "TESTING");

        mvc.perform(patch(EP + "/" + id + "/cancel")).andExpect(status().isConflict());
    }

    // ── HR quyết định ───────────────────────────────────────────────────

    /**
     * TC-025 — Happy path VÀ điểm cần chốt nghiệp vụ (SCR-09): HR duyệt thẳng từ
     * PENDING, không cần TL đánh giá trước. Duyệt xong kỹ năng được GẮN vào hồ sơ
     * nhân sự và bậc được nâng — hai hiệu ứng nằm ở bảng khác.
     *
     * <p>Nếu nhóm chốt là bắt buộc qua TL, test này đổi kỳ vọng thành 409.
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-025 | PATCH /{id}/decision | APPROVE từ PENDING → 200 + PASSED + gắn kỹ năng + nâng bậc")
    void tc025_hrDuyetThangTuPending() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"newLevelId\":2,\"hrComment\":\"Dat yeu cau\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PASSED"))
           .andExpect(jsonPath("$.decidedByName").value("Test HR"));

        var staff = staffRepo.findById(1).orElseThrow();
        assertThat(staff.getSkills()).extracting("skillsetId").contains(1);
        assertThat(staff.getJobLevel().getJobLevelId()).as("bậc phải được nâng").isEqualTo(2);
    }

    /** TC-026 — Từ chối → NOT_PASSED, hồ sơ nhân sự không đổi. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-026 | PATCH /decision | REJECT → 200 + NOT_PASSED + hồ sơ không đổi")
    void tc026_hrTuChoi() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"hrComment\":\"Chua du bang chung\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("NOT_PASSED"));

        assertThat(staffRepo.findById(1).orElseThrow().getSkills()).isEmpty();
    }

    /**
     * TC-027 — TESTING mà CHƯA có kết quả đánh giá ({@code assessedAt} null) thì
     * chưa quyết được. Đây là chỗ duy nhất phân biệt "mới lên lịch" với "đã đánh
     * giá xong", vì hai trạng thái đó dùng chung chuỗi "TESTING".
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-027 | PATCH /decision | TESTING chưa có kết quả đánh giá → 409")
    void tc027_chuaCoKetQuaDanhGia() throws Exception {
        Long id = yeuCau(1, 1, "TESTING", null);

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ quyết định được yêu cầu đang chờ (PENDING) hoặc đã có kết quả đánh giá"));
    }

    /** TC-028 — Cùng trạng thái TESTING nhưng đã có kết quả thì quyết được. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-028 | PATCH /decision | TESTING đã có kết quả → 200 + PASSED")
    void tc028_daCoKetQuaDanhGia() throws Exception {
        Long id = yeuCau(1, 1, "TESTING", OffsetDateTime.now());

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PASSED"));
    }

    /** TC-029 — Quyết định hai lần. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-029 | PATCH /decision | yêu cầu đã PASSED → 409")
    void tc029_quyetDinhHaiLan() throws Exception {
        Long id = yeuCau(1, 1, "PASSED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict());
    }

    /** TC-030 — Input Validation: decision ngoài bộ giá trị. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-030 | PATCH /decision | decision=MAYBE → 400")
    void tc030_decisionKhongHopLe() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision")
                   .value("Quyết định phải là APPROVE hoặc REJECT"));
    }

    /** TC-031 — Bậc chỉ định để áp không tồn tại. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-031 | PATCH /decision | newLevelId=9999 → 400")
    void tc031_bacKhongTonTai() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"newLevelId\":9999}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Level được chọn không tồn tại hoặc không còn hoạt động"));
    }

    /**
     * TC-032 — Duyệt mà không chỉ định bậc mới: kỹ năng vẫn được gắn vào hồ sơ
     * nhưng bậc giữ nguyên (không có khuyến nghị nâng bậc từ TL).
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-032 | PATCH /decision | APPROVE không có newLevelId → gắn kỹ năng, giữ nguyên bậc")
    void tc032_duyetKhongDoiBac() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk());

        var staff = staffRepo.findById(1).orElseThrow();
        assertThat(staff.getSkills()).extracting("skillsetId").contains(1);
        assertThat(staff.getJobLevel().getJobLevelId()).as("bậc giữ nguyên Junior").isEqualTo(1);
    }

    /** TC-033 — Security: TL không quyết định được (chỉ đánh giá). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-033 | PATCH /decision | sai role (TL) → 403")
    void tc033_saiRoleQuyetDinh() throws Exception {
        Long id = yeuCau(1, 1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isForbidden());
    }
}
