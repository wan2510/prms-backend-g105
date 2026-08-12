package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.EvaluationSchedule;
import com.g105.prms_backend.model.entity.SkillUpdateRequest;
import com.g105.prms_backend.repository.EvaluationScheduleRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.SkillUpdateRequestRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_EvaluationScheduleController (UC-15/16/42 — lịch đánh giá kỹ năng).
 *
 * <p>Luồng đầy đủ, nối tiếp module Skill Request:</p>
 * <pre>
 *   TL đặt lịch      → schedule PENDING   + yêu cầu kỹ năng chuyển sang TESTING
 *   Staff nhận lịch  → schedule ACCEPTED
 *   Staff từ chối    → schedule DECLINED  + yêu cầu QUAY VỀ PENDING cho TL đặt lại
 *   TL thu hồi       → schedule CANCELLED + yêu cầu quay về PENDING
 *   TL ghi kết quả   → schedule COMPLETED + yêu cầu có assessedAt, chờ HR quyết
 * </pre>
 *
 * <p>Điểm đáng chú ý nhất: mỗi thao tác trên lịch đều KÉO THEO thay đổi trạng
 * thái ở bảng {@code skill_update_request}. Đó là loại liên đới chỉ integration
 * test bắt được — TC-008, TC-014, TC-017 kiểm đúng các cặp này.</p>
 *
 * <p>Chốt chặn vòng lặp vô hạn: Staff từ chối đủ 5 lần cho cùng một yêu cầu thì
 * yêu cầu tự CANCELLED thay vì quay về hàng đợi mãi (TC-015).</p>
 */
class EvaluationScheduleControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/evaluation-schedules";

    @Autowired
    private EvaluationScheduleRepository scheduleRepo;

    @Autowired
    private SkillUpdateRequestRepository requestRepo;

    @Autowired
    private SkillsetRepository skillsetRepo;

    @Autowired
    private JobLevelRepository jobLevelRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String taoLich(int staffId, Long skillRequestId, OffsetDateTime luc) {
        return """
               {"staffId":%d,%s"proposedTime":"%s","scope":"Danh gia ky nang Java"}
               """.formatted(staffId,
                             skillRequestId == null ? "" : "\"skillRequestId\":" + skillRequestId + ",",
                             luc);
    }

    /** Yêu cầu cập nhật kỹ năng của staff_01 ở trạng thái chỉ định. */
    private SkillUpdateRequest yeuCau(int staffId, String status) {
        return requestRepo.save(SkillUpdateRequest.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .skillset(skillsetRepo.findById(1).orElseThrow())
                .requestedLevel(jobLevelRepo.findById(2).orElseThrow())
                .justification("Ly do kiem thu")
                .status(status)
                .deleted(false)
                .build());
    }

    /** Lịch đánh giá dựng sẵn, tl_01 gửi cho nhân sự chỉ định. */
    private Long lich(int staffId, String status, SkillUpdateRequest yeuCau) {
        return scheduleRepo.save(EvaluationSchedule.builder()
                .skillRequest(yeuCau)
                .staff(staffRepo.findById(staffId).orElseThrow())
                .teamLead(staffRepo.findById(2).orElseThrow())
                .proposedTime(OffsetDateTime.now().plusDays(7))
                .scope("Danh gia ky nang Java")
                .status(status)
                .deleted(false)
                .build()).getScheduleId();
    }

    // ── UC-15: TL đặt lịch ──────────────────────────────────────────────

    /**
     * TC-001 — Happy path. Đặt lịch có gắn yêu cầu kỹ năng thì yêu cầu đó phải
     * chuyển sang TESTING ngay, để Staff không sửa/huỷ được nữa.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-001 | POST /evaluation-schedules | hợp lệ → 201 + PENDING + yêu cầu chuyển TESTING")
    void tc001_datLich() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "PENDING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, yc.getSkillRequestId(), OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.teamLeadName").value("Test Team Lead"));

        assertThat(requestRepo.findById(yc.getSkillRequestId()).orElseThrow().getStatus())
                .as("yêu cầu kỹ năng phải chuyển sang TESTING khi đã có lịch")
                .isEqualTo("TESTING");
    }

    /** TC-002 — Đặt lịch không gắn yêu cầu nào (TL chủ động đánh giá) vẫn hợp lệ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | POST /evaluation-schedules | không gắn yêu cầu kỹ năng → 201")
    void tc002_datLichKhongGanYeuCau() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, null, OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.skillRequestId").doesNotExist());
    }

    /** TC-003 — UC-15 BR-01: thời điểm đánh giá phải nằm trong tương lai. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-003 | POST /evaluation-schedules | thời điểm trong quá khứ → 400 (BR-01)")
    void tc003_thoiDiemQuaKhu() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, null, OffsetDateTime.now().minusDays(1))))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Thời điểm đánh giá phải nằm trong tương lai."));
    }

    /** TC-004 — UC-15 BR-02: mỗi nhân sự chỉ có một lịch đang chờ phản hồi. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-004 | POST /evaluation-schedules | nhân sự đã có lịch chờ → 409 (BR-02)")
    void tc004_daCoLichCho() throws Exception {
        lich(1, "PENDING", null);

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, null, OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Nhân viên này đang có một lịch đánh giá chờ phản hồi."));
    }

    /** TC-005 — Phạm vi dữ liệu: chỉ đặt lịch cho nhân sự trong team mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-005 | POST /evaluation-schedules | nhân sự ngoài team (pm_01) → 403")
    void tc005_nhanSuNgoaiTeam() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(3, null, OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Nhân viên này không thuộc team bạn phụ trách"));
    }

    /** TC-006 — Yêu cầu kỹ năng gắn kèm phải thuộc về đúng nhân sự được chọn. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-006 | POST /evaluation-schedules | yêu cầu kỹ năng của người khác → 400")
    void tc006_yeuCauCuaNguoiKhac() throws Exception {
        SkillUpdateRequest cuaStaff02 = yeuCau(8, "PENDING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, cuaStaff02.getSkillRequestId(),
                                OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Yêu cầu kỹ năng không thuộc về nhân viên được chọn"));
    }

    /** TC-007 — Chỉ lập lịch được cho yêu cầu đang chờ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-007 | POST /evaluation-schedules | yêu cầu đã PASSED → 409")
    void tc007_yeuCauDaXuLy() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "PASSED");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, yc.getSkillRequestId(), OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isConflict());
    }

    /** TC-008 — Input Validation. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-008 | POST /evaluation-schedules | thiếu scope → 400")
    void tc008_thieuScope() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"staffId":1,"proposedTime":"%s","scope":""}
                                 """.formatted(OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.scope").value("Phạm vi đánh giá là bắt buộc"));
    }

    /** TC-009 — Security: chỉ TL đặt lịch. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | POST /evaluation-schedules | sai role (STAFF) → 403")
    void tc009_saiRoleDatLich() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taoLich(1, null, OffsetDateTime.now().plusDays(7))))
           .andExpect(status().isForbidden());
    }

    // ── danh sách: 2 phạm vi ────────────────────────────────────────────

    /** TC-010 — TL thấy lịch do chính mình gửi. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-010 | GET /evaluation-schedules | TL → 200 + lịch mình đã gửi")
    void tc010_tlThayLichMinhGui() throws Exception {
        lich(1, "PENDING", null);
        lich(8, "PENDING", null);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-011 — Staff chỉ thấy lịch gửi cho chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | GET /evaluation-schedules | Staff → 200 + chỉ lịch của mình")
    void tc011_staffThayLichCuaMinh() throws Exception {
        lich(1, "PENDING", null);
        lich(8, "PENDING", null);

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /** TC-012 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-012 | GET /evaluation-schedules?status=ACCEPTED | → 200 + lọc đúng")
    void tc012_locTheoTrangThai() throws Exception {
        lich(1, "PENDING", null);
        lich(8, "ACCEPTED", null);

        mvc.perform(get(EP).param("status", "ACCEPTED"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-013 — NFR-SEC01. */
    @Test
    @DisplayName("TC-013 | GET /evaluation-schedules | không có phiên → 401")
    void tc013_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── UC-42: Staff phản hồi ───────────────────────────────────────────

    /** TC-014 — Happy path: nhận lịch. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | PATCH /{id}/respond | ACCEPT → 200 + ACCEPTED + ghi thời điểm phản hồi")
    void tc014_nhanLich() throws Exception {
        Long id = lich(1, "PENDING", null);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPT\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ACCEPTED"))
           .andExpect(jsonPath("$.respondedAt").isNotEmpty());
    }

    /**
     * TC-015 — Từ chối thì yêu cầu kỹ năng QUAY VỀ PENDING để TL đặt lịch khác,
     * chứ không kẹt ở TESTING.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-015 | PATCH /respond | DECLINE → 200 + yêu cầu kỹ năng quay về PENDING")
    void tc015_tuChoiThiTraVeHangDoi() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "TESTING");
        Long id = lich(1, "PENDING", yc);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"DECLINE\",\"reason\":\"Ban du an\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("DECLINED"))
           .andExpect(jsonPath("$.declineReason").value("Ban du an"));

        assertThat(requestRepo.findById(yc.getSkillRequestId()).orElseThrow().getStatus())
                .isEqualTo("PENDING");
    }

    /**
     * TC-016 — Chốt chặn vòng lặp vô hạn: đủ 5 lần từ chối cho CÙNG một yêu cầu
     * thì yêu cầu tự CANCELLED thay vì quay về hàng đợi mãi. Ở đây dựng sẵn 4 lịch
     * đã DECLINED rồi từ chối lần thứ 5.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-016 | PATCH /respond | DECLINE lần thứ 5 → yêu cầu kỹ năng tự CANCELLED")
    void tc016_quaNguongTuChoi() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "TESTING");
        for (int i = 0; i < 4; i++) {
            lich(1, "DECLINED", yc);
        }
        Long id = lich(1, "PENDING", yc);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"DECLINE\",\"reason\":\"Van ban\"}"))
           .andExpect(status().isOk());

        assertThat(requestRepo.findById(yc.getSkillRequestId()).orElseThrow().getStatus())
                .as("quá 5 lần từ chối thì đóng hẳn yêu cầu")
                .isEqualTo("CANCELLED");
    }

    /** TC-017 — Phạm vi dữ liệu: chỉ phản hồi lịch gửi cho chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-017 | PATCH /respond | lịch của người khác → 403")
    void tc017_lichNguoiKhac() throws Exception {
        Long id = lich(8, "PENDING", null);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPT\"}"))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message")
                   .value("Bạn chỉ có thể phản hồi lịch đánh giá gửi cho chính mình"));
    }

    /** TC-018 — Phản hồi hai lần. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-018 | PATCH /respond | lịch đã ACCEPTED → 409")
    void tc018_phanHoiHaiLan() throws Exception {
        Long id = lich(1, "ACCEPTED", null);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPT\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Lịch đánh giá này không còn hiệu lực."));
    }

    /** TC-019 — Input Validation. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-019 | PATCH /respond | decision=MAYBE → 400")
    void tc019_decisionKhongHopLe() throws Exception {
        Long id = lich(1, "PENDING", null);

        mvc.perform(patch(EP + "/" + id + "/respond").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision").value("Quyết định phải là ACCEPT hoặc DECLINE"));
    }

    // ── TL thu hồi lịch ─────────────────────────────────────────────────

    /** TC-020 — Happy path: thu hồi thì yêu cầu kỹ năng cũng quay về hàng đợi. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-020 | PATCH /{id}/withdraw | → 200 + CANCELLED + yêu cầu về PENDING")
    void tc020_thuHoiLich() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "TESTING");
        Long id = lich(1, "PENDING", yc);

        mvc.perform(patch(EP + "/" + id + "/withdraw"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(requestRepo.findById(yc.getSkillRequestId()).orElseThrow().getStatus())
                .isEqualTo("PENDING");
    }

    /** TC-021 — Chỉ thu hồi được lịch còn chờ phản hồi. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-021 | PATCH /withdraw | lịch đã ACCEPTED → 409")
    void tc021_thuHoiLichDaNhan() throws Exception {
        Long id = lich(1, "ACCEPTED", null);

        mvc.perform(patch(EP + "/" + id + "/withdraw"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Chỉ thu hồi được lịch đang chờ phản hồi"));
    }

    /** TC-022 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-022 | PATCH /evaluation-schedules/9999/withdraw | không tồn tại → 404")
    void tc022_khongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/withdraw"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy lịch đánh giá"));
    }

    // ── UC-16: TL ghi kết quả ───────────────────────────────────────────

    /**
     * TC-023 — Happy path. Ghi kết quả chuyển lịch sang COMPLETED và đặt
     * {@code assessedAt} cho yêu cầu kỹ năng — chính giá trị đó mở khoá cho HR
     * quyết định (xem TC_SkillRequestController TC-027/TC-028).
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-023 | POST /{id}/result | → 200 + lịch COMPLETED + yêu cầu có kết quả đánh giá")
    void tc023_ghiKetQua() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "TESTING");
        Long id = lich(1, "ACCEPTED", yc);

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"comments":"Lam tot phan Java core",
                                  "recommendation":"UPGRADE"}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.assessedLevelName").value("Senior"))
           .andExpect(jsonPath("$.recommendation").value("UPGRADE"))
           .andExpect(jsonPath("$.assessedByName").value("Test Team Lead"));

        assertThat(scheduleRepo.findById(id).orElseThrow().getStatus()).isEqualTo("COMPLETED");
        assertThat(requestRepo.findById(yc.getSkillRequestId()).orElseThrow().getAssessedAt())
                .as("assessedAt là cờ mở khoá cho bước HR quyết định")
                .isNotNull();
    }

    /** TC-024 — Nhân sự phải xác nhận lịch trước khi TL ghi kết quả. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-024 | POST /result | lịch còn PENDING (chưa xác nhận) → 409")
    void tc024_chuaXacNhanLich() throws Exception {
        Long id = lich(1, "PENDING", yeuCau(1, "TESTING"));

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"comments":"Nhan xet","recommendation":"UPGRADE"}
                                 """))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Nhân viên chưa xác nhận lịch đánh giá này."));
    }

    /**
     * TC-025 — Lịch không gắn yêu cầu kỹ năng (TL chủ động đánh giá) thì phải chỉ
     * định kỹ năng khi gửi kết quả, vì hệ thống cần tạo bản ghi yêu cầu để treo
     * kết quả lên.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-025 | POST /result | lịch không gắn yêu cầu + thiếu skillsetId → 400")
    void tc025_thieuKyNangKhiKhongGanYeuCau() throws Exception {
        Long id = lich(1, "ACCEPTED", null);

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"comments":"Nhan xet","recommendation":"UPGRADE"}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Chọn kỹ năng được đánh giá trước khi gửi kết quả"));
    }

    /**
     * TC-026 — <b>LỆCH (B-14).</b> Đường "TL chủ động đánh giá" (lịch không gắn
     * yêu cầu kỹ năng) HỎNG HOÀN TOÀN: {@code recordResult()} tự dựng một
     * {@code SkillUpdateRequest} nhưng KHÔNG đặt {@code requestedLevel}, trong khi
     * cột {@code target_level_id} là NOT NULL → INSERT đổ, trả 500.
     *
     * <p>Kỳ vọng ĐÚNG là 200 kèm bản ghi yêu cầu tự tạo. Test đang khẳng định hành
     * vi hiện tại (500) để suite phản ánh trung thực; sửa xong thì đổi lại thành
     * {@code isOk()} và assert thêm {@code skillName}.
     *
     * <p>CỐ Ý không truy vấn repository sau lời gọi này: INSERT đổ làm hỏng
     * persistence context, mọi truy vấn sau đó kích hoạt auto-flush và ném
     * {@code AssertionFailure} của Hibernate chứ không phải lỗi nghiệp vụ.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-026 | POST /result | LỆCH: lịch không gắn yêu cầu → 500 thay vì 200 (B-14)")
    void tc026_tuTaoYeuCauKhiChiDinhKyNang() throws Exception {
        Long id = lich(1, "ACCEPTED", null);

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"skillsetId":1,"comments":"Nhan xet",
                                  "recommendation":"NO_CHANGE"}
                                 """))
           .andExpect(status().isInternalServerError());
    }

    /** TC-027 — Mỗi lịch chỉ ghi kết quả một lần. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-027 | POST /result | ghi kết quả lần 2 → 409")
    void tc027_ghiKetQuaHaiLan() throws Exception {
        SkillUpdateRequest yc = yeuCau(1, "TESTING");
        Long id = lich(1, "ACCEPTED", yc);
        String body = """
                      {"assessedLevelId":2,"comments":"Nhan xet","recommendation":"UPGRADE"}
                      """;

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
           .andExpect(status().isOk());

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
           .andExpect(status().isConflict());
    }

    /** TC-028 — Input Validation: khuyến nghị ngoài bộ giá trị. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-028 | POST /result | recommendation=GOOD → 400")
    void tc028_khuyenNghiKhongHopLe() throws Exception {
        Long id = lich(1, "ACCEPTED", yeuCau(1, "TESTING"));

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"comments":"Nhan xet","recommendation":"GOOD"}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.recommendation")
                   .value("Khuyến nghị phải là UPGRADE, NO_CHANGE hoặc NEEDS_TRAINING"));
    }

    /** TC-029 — Bậc đánh giá không tồn tại. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-029 | POST /result | assessedLevelId=9999 → 400")
    void tc029_bacKhongTonTai() throws Exception {
        Long id = lich(1, "ACCEPTED", yeuCau(1, "TESTING"));

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":9999,"comments":"Nhan xet","recommendation":"UPGRADE"}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Level đánh giá không tồn tại hoặc không còn hoạt động"));
    }

    /** TC-030 — Security: Staff không ghi kết quả cho chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-030 | POST /result | sai role (STAFF) → 403")
    void tc030_saiRoleGhiKetQua() throws Exception {
        Long id = lich(1, "ACCEPTED", yeuCau(1, "TESTING"));

        mvc.perform(post(EP + "/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assessedLevelId":2,"comments":"Nhan xet","recommendation":"UPGRADE"}
                                 """))
           .andExpect(status().isForbidden());
    }
}
