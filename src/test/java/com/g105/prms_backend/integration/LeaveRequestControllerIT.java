package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.g105.prms_backend.model.entity.LeaveRequest;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.LeaveRequestRepository;
import com.g105.prms_backend.repository.NotificationRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_LeaveRequestController (SCR-03/05 — Leave Request).
 *
 * <p>Bốn vai trò, bốn phạm vi khác nhau trên CÙNG một endpoint GET: Staff thấy đơn
 * của mình, TL thấy đơn của team mình, RM và Director thấy toàn trung tâm. Người
 * DUYỆT là TL (không phải RM) vì data model chỉ TL mới mang {@code team_id}; RM
 * chỉ còn quyền yêu cầu xem xét lại một đơn đã quyết định.</p>
 *
 * <p><b>Lưu ý về hằng số trạng thái:</b> duyệt đơn cho ra
 * {@code "ACCEPTED"}, KHÔNG phải {@code "APPROVED"} — xem
 * {@code HrStatus.LEAVE_APPROVED}. Viết nhầm chỗ này là test đỏ ngay.</p>
 *
 * <p>Ngày dùng {@code LocalDate.now()} vì luật nghiệp vụ chặn ngày bắt đầu trong
 * quá khứ — không thể cố định mốc như các module khác.</p>
 */
class LeaveRequestControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/leave-requests";

    @Autowired
    private LeaveRequestRepository leaveRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ConflictCaseRepository conflictRepo;

    @Autowired
    private NotificationRepository notificationRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String body(LocalDate tu, LocalDate den, String lyDo) {
        return """
               {"type":"ANNUAL","startDate":"%s","endDate":"%s","reason":"%s"}
               """.formatted(tu, den, lyDo);
    }

    private String donHopLe() {
        return body(LocalDate.now().plusDays(10), LocalDate.now().plusDays(12), "Ve que");
    }

    /** Đơn nghỉ dựng sẵn ở trạng thái chỉ định, để không phải diễn lại cả luồng. */
    private Long don(int staffId, String status) {
        return don(staffId, status, LocalDate.now().plusDays(10), LocalDate.now().plusDays(12));
    }

    private Long don(int staffId, String status, LocalDate tu, LocalDate den) {
        return leaveRepo.save(LeaveRequest.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .type("ANNUAL")
                .startDate(tu)
                .endDate(den)
                .reason("Ly do kiem thu")
                .status(status)
                .deleted(false)
                .build()).getLeaveRequestId();
    }

    // ── danh sách: 4 vai trò, 3 phạm vi ─────────────────────────────────

    /** TC-001 — Staff chỉ thấy đơn của chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /leave-requests | Staff → 200 + chỉ đơn của mình")
    void tc001_staffThayDonCuaMinh() throws Exception {
        don(1, "PENDING");
        don(8, "PENDING");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /** TC-002 — TL thấy đơn của cả team mình phụ trách (staff_01 + staff_02). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /leave-requests | TL → 200 + đơn của cả team")
    void tc002_tlThayDonCuaTeam() throws Exception {
        don(1, "PENDING");
        don(8, "PENDING");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-003 — RM thấy toàn trung tâm, kể cả người ngoài mọi team. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-003 | GET /leave-requests | RM → 200 + toàn trung tâm (cả người ngoài team)")
    void tc003_rmThayToanBo() throws Exception {
        don(1, "PENDING");
        don(3, "PENDING"); // pm_01, không thuộc team nào

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-004 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-004 | GET /leave-requests?status=PENDING | → 200 + lọc đúng")
    void tc004_locTheoTrangThai() throws Exception {
        don(1, "PENDING");
        don(8, "ACCEPTED");

        mvc.perform(get(EP).param("status", "PENDING"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /**
     * TC-005 — Lọc theo khoảng ngày là phép GIAO NHAU, không phải chứa trọn: đơn
     * chỉ cần chạm vào khoảng lọc là được tính.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-005 | GET /leave-requests?from&to | lọc theo giao nhau khoảng ngày")
    void tc005_locTheoNgay() throws Exception {
        don(1, "PENDING", LocalDate.now().plusDays(10), LocalDate.now().plusDays(12));
        don(8, "PENDING", LocalDate.now().plusDays(60), LocalDate.now().plusDays(62));

        mvc.perform(get(EP)
                        .param("from", LocalDate.now().plusDays(5).toString())
                        .param("to", LocalDate.now().plusDays(20).toString()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-006 — Security: PM không nằm trong 4 vai trò được xem. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /leave-requests | sai role (PM) → 403")
    void tc006_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /leave-requests | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── Staff nộp đơn ───────────────────────────────────────────────────

    /** TC-008 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-008 | POST /leave-requests | hợp lệ → 201 + PENDING")
    void tc008_nopDon() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(donHopLe()))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.teamName").value("Backend Team"));

        assertThat(leaveRepo.count()).isEqualTo(1);
    }

    /** TC-009 — Lỗi nghiệp vụ: ngày kết thúc trước ngày bắt đầu. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | POST /leave-requests | endDate < startDate → 400")
    void tc009_ngayNguoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().plusDays(12), LocalDate.now().plusDays(10), "Ve que")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày kết thúc phải bằng hoặc sau ngày bắt đầu."));
    }

    /** TC-010 — Lỗi nghiệp vụ: không xin nghỉ lùi về quá khứ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-010 | POST /leave-requests | startDate trong quá khứ → 400")
    void tc010_ngayQuaKhu() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().minusDays(5), LocalDate.now().plusDays(1), "Ve que")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày bắt đầu không được ở trong quá khứ."));
    }

    /** TC-011 — Boundary: xin nghỉ từ hôm nay vẫn hợp lệ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | POST /leave-requests | startDate = hôm nay → 201")
    void tc011_xinNghiTuHomNay() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now(), LocalDate.now().plusDays(1), "Viec gap")))
           .andExpect(status().isCreated());
    }

    /** TC-012 — Lỗi nghiệp vụ: trùng một phần với đơn đang chờ duyệt của chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-012 | POST /leave-requests | trùng khoảng với đơn PENDING → 409")
    void tc012_trungLich() throws Exception {
        don(1, "PENDING", LocalDate.now().plusDays(10), LocalDate.now().plusDays(15));

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().plusDays(14), LocalDate.now().plusDays(20), "Ve que")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Bạn đã có đơn nghỉ phép trùng một phần khoảng thời gian này."));
    }

    /** TC-013 — Đơn đã huỷ không chặn đơn mới trùng lịch. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-013 | POST /leave-requests | trùng với đơn ĐÃ HUỶ → 201 (không bị chặn)")
    void tc013_donDaHuyKhongChan() throws Exception {
        don(1, "CANCELLED", LocalDate.now().plusDays(10), LocalDate.now().plusDays(15));

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(donHopLe()))
           .andExpect(status().isCreated());
    }

    /** TC-014 — Input Validation. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | POST /leave-requests | thiếu lý do → 400")
    void tc014_thieuLyDo() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().plusDays(10), LocalDate.now().plusDays(12), "")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.reason").value("Lý do là bắt buộc"));
    }

    /** TC-015 — Security: chỉ Staff nộp đơn; TL là người duyệt. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-015 | POST /leave-requests | sai role (TL) → 403")
    void tc015_saiRoleNop() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(donHopLe()))
           .andExpect(status().isForbidden());
    }

    // ── Staff sửa / huỷ ─────────────────────────────────────────────────

    /** TC-016 — Happy path: sửa đơn còn chờ duyệt. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-016 | PUT /leave-requests/{id} | đang PENDING → 200 + DB đổi")
    void tc016_suaDon() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().plusDays(20), LocalDate.now().plusDays(22), "Doi lich")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reason").value("Doi lich"));

        assertThat(leaveRepo.findById(id).orElseThrow().getStartDate())
                .isEqualTo(LocalDate.now().plusDays(20));
    }

    /**
     * TC-017 — Sửa đơn mà giữ nguyên khoảng thời gian cũ phải đi lọt: phép kiểm
     * tra trùng lịch loại chính đơn đang sửa ra, nếu không nó sẽ tự chặn mình.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-017 | PUT /leave-requests/{id} | giữ nguyên khoảng ngày → 200 (không tự chặn)")
    void tc017_suaGiuNguyenNgay() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body(LocalDate.now().plusDays(10), LocalDate.now().plusDays(12), "Sua ly do")))
           .andExpect(status().isOk());
    }

    /** TC-018 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-018 | PUT /leave-requests/{id} | đơn của người khác → 403")
    void tc018_suaDonNguoiKhac() throws Exception {
        Long id = don(8, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(donHopLe()))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn chỉ có thể sửa đơn của chính mình"));
    }

    /** TC-019 — Đã quyết định thì khoá sửa. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-019 | PUT /leave-requests/{id} | đã ACCEPTED → 409")
    void tc019_suaDonDaDuyet() throws Exception {
        Long id = don(1, "ACCEPTED");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(donHopLe()))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Chỉ sửa được đơn đang chờ duyệt"));
    }

    /** TC-020 — Happy path: huỷ đơn. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-020 | PATCH /leave-requests/{id}/cancel | → 200 + CANCELLED")
    void tc020_huyDon() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/cancel"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    /** TC-021 — Huỷ đơn đã quyết định. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-021 | PATCH /cancel | đơn đã ACCEPTED → 409")
    void tc021_huyDonDaDuyet() throws Exception {
        Long id = don(1, "ACCEPTED");

        mvc.perform(patch(EP + "/" + id + "/cancel")).andExpect(status().isConflict());
    }

    /** TC-022 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-022 | PATCH /leave-requests/9999/cancel | không tồn tại → 404")
    void tc022_huyKhongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/cancel"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy yêu cầu nghỉ phép"));
    }

    // ── TL duyệt / từ chối ──────────────────────────────────────────────

    /**
     * TC-023 — Happy path. Trạng thái sau khi duyệt là {@code ACCEPTED}, và người
     * nộp đơn nhận thông báo in-app (FT-22) chứ không phải tự vào xem mới biết.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-023 | PATCH /{id}/decision | APPROVE → 200 + ACCEPTED + báo người nộp")
    void tc023_tlDuyet() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.request.status").value("ACCEPTED"))
           .andExpect(jsonPath("$.request.decidedByName").value("Test Team Lead"))
           .andExpect(jsonPath("$.warning").doesNotExist());

        // account_id của staff_01 là 1 (xem seed)
        assertThat(notificationRepo.findByRecipient_UserIdOrderByCreatedAtDesc(1))
                .as("FT-22: người nộp đơn phải nhận thông báo kết quả")
                .isNotEmpty();
    }

    /**
     * TC-024 — Duyệt đơn trùng với phân công đang hiệu lực: vẫn duyệt được nhưng
     * trả kèm cảnh báo, liệt kê phân công bị ảnh hưởng, VÀ tự sinh một
     * LEAVE_CONFLICT để RM/Director theo dõi.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-024 | PATCH /decision APPROVE | trùng phân công → 200 + cảnh báo + sinh LEAVE_CONFLICT")
    void tc024_duyetTrungPhanCong() throws Exception {
        Long id = don(1, "PENDING");
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(1).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationPercent(new BigDecimal("50.00"))
                .startDate(LocalDate.now())
                .endDate(LocalDate.now().plusDays(60))
                .status("ACTIVE")
                .deleted(false)
                .build());

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.request.status").value("ACCEPTED"))
           .andExpect(jsonPath("$.warning").isNotEmpty())
           .andExpect(jsonPath("$.affectedAssignments.length()").value(1));

        assertThat(conflictRepo.findAllByOrderByDetectedAtDesc())
                .as("phải sinh conflict LEAVE_CONFLICT để RM/Director rà soát")
                .anyMatch(c -> "LEAVE_CONFLICT".equals(c.getConflictType()));
    }

    /** TC-025 — Từ chối bắt buộc nêu lý do. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-025 | PATCH /decision | REJECT thiếu lý do → 400")
    void tc025_tuChoiThieuLyDo() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Lý do từ chối là bắt buộc"));
    }

    /** TC-026 — Happy path: từ chối kèm lý do. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-026 | PATCH /decision | REJECT có lý do → 200 + REJECTED")
    void tc026_tuChoi() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"Dang cao diem du an\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.request.status").value("REJECTED"))
           .andExpect(jsonPath("$.request.decisionReason").value("Dang cao diem du an"));
    }

    /** TC-027 — Input Validation: decision ngoài APPROVE/REJECT. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-027 | PATCH /decision | decision=MAYBE → 400")
    void tc027_decisionKhongHopLe() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision")
                   .value("Quyết định phải là APPROVE hoặc REJECT"));
    }

    /** TC-028 — Chuyển trạng thái sai: quyết định hai lần. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-028 | PATCH /decision | đơn đã ACCEPTED → 409")
    void tc028_quyetDinhHaiLan() throws Exception {
        Long id = don(1, "ACCEPTED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Yêu cầu này đã được quyết định trước đó."));
    }

    /**
     * TC-029 — Phạm vi dữ liệu: pm_01 không thuộc team nào, nên tl_01 đúng vai trò
     * nhưng vẫn không duyệt được đơn của người đó.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-029 | PATCH /decision | nhân viên ngoài team → 403")
    void tc029_duyetDonNgoaiTeam() throws Exception {
        Long id = don(3, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isForbidden());
    }

    /** TC-030 — Security: RM không còn quyền duyệt (đã chuyển sang TL). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-030 | PATCH /decision | RM → 403 (quyền duyệt đã chuyển cho TL)")
    void tc030_rmKhongDuyetDuoc() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isForbidden());
    }

    // ── RM yêu cầu xem xét lại ──────────────────────────────────────────

    /**
     * TC-031 — Happy path: đơn đã quyết định quay về PENDING, xoá dấu người quyết
     * định cũ, và lý do được gắn tiền tố để TL biết vì sao bị mở lại.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-031 | PATCH /{id}/reopen | đơn ACCEPTED → 200 + về PENDING + xoá người quyết định")
    void tc031_moLaiDon() throws Exception {
        Long id = don(1, "ACCEPTED");

        mvc.perform(patch(EP + "/" + id + "/reopen").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"reason\":\"Can ra soat lai nhan luc\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.decidedByName").doesNotExist())
           .andExpect(jsonPath("$.decisionReason")
                   .value("[RM yêu cầu xem xét lại] Can ra soat lai nhan luc"));
    }

    /** TC-032 — Chỉ mở lại được đơn ĐÃ quyết định. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-032 | PATCH /reopen | đơn đang PENDING → 409")
    void tc032_moLaiDonChuaQuyetDinh() throws Exception {
        Long id = don(1, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/reopen").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"reason\":\"Ly do\"}"))
           .andExpect(status().isConflict());
    }

    /** TC-033 — Bắt buộc nêu lý do khi mở lại. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-033 | PATCH /reopen | không có body → 400")
    void tc033_moLaiThieuLyDo() throws Exception {
        Long id = don(1, "REJECTED");

        mvc.perform(patch(EP + "/" + id + "/reopen"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Lý do yêu cầu xem xét lại là bắt buộc"));
    }

    /** TC-034 — Security: chỉ RM mở lại được. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-034 | PATCH /reopen | sai role (TL) → 403")
    void tc034_saiRoleMoLai() throws Exception {
        Long id = don(1, "ACCEPTED");

        mvc.perform(patch(EP + "/" + id + "/reopen").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"reason\":\"Ly do\"}"))
           .andExpect(status().isForbidden());
    }
}
