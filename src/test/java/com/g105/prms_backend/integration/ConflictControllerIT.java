package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.g105.prms_backend.model.entity.Conflict;
import com.g105.prms_backend.model.entity.ResolutionProposal;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ResolutionProposalRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.VoteRepository;

/**
 * L2 — sheet TC_ConflictController (UC-31/32/34/35/37, SCR-20/35/36).
 *
 * <p>Vòng đời một vụ việc xung đột:</p>
 * <pre>
 *   Hệ thống phát hiện / Staff báo cáo → DETECTED
 *   RM bắt đầu phân tích               → ANALYSING
 *   TL·RM·PM·Director đề xuất phương án (chỉ khi ANALYSING)
 *   4 vai trò trên bỏ phiếu Approve/Reject cho từng phương án
 *   RM chốt: RESOLVE → CLOSED, hoặc ESCALATE → RAISING
 * </pre>
 *
 * <p>Phạm vi đọc khác nhau theo vai trò: RM/HR/Director thấy toàn bộ, PM chỉ
 * thấy vụ việc của nhân sự đang làm trong dự án mình, TL chỉ thấy team mình
 * (TC-002 → TC-004).</p>
 *
 * <p><b>Hai điểm ghi nhận lệch</b>, xem {@code docs/BUGS_FROM_IT.md}: hệ thống
 * không tự phát hiện quá tải từ allocation (B-02, TC-021) và trạng thái
 * "đã đẩy lên Giám đốc" được ghi bằng hai chuỗi khác nhau ở hai service
 * (B-15, TC-020).</p>
 */
class ConflictControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/conflicts";

    @Autowired
    private ConflictCaseRepository conflictRepo;

    @Autowired
    private ResolutionProposalRepository proposalRepo;

    @Autowired
    private VoteRepository voteRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    /** Vụ việc của một nhân sự ở trạng thái chỉ định. */
    private Long vuViec(int staffId, String status) {
        return conflictRepo.save(Conflict.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .conflictType("OVER_ALLOCATION")
                .status(status)
                .description("Mo ta kiem thu")
                .build()).getConflictCaseId();
    }

    /** Phương án đề xuất gắn với một vụ việc. */
    private Long phuongAn(Long caseId, String responseStatus) {
        return proposalRepo.save(ResolutionProposal.builder()
                .conflictCase(conflictRepo.findById(caseId).orElseThrow())
                .proposedBy(staffRepo.findById(4).orElseThrow())
                .optionType("REDUCE_ALLOCATION")
                .description("Giam phan bo xuong 50%")
                .responseStatus(responseStatus)
                .build()).getProposalId();
    }

    /** Phân bổ để staff_01 có mặt trong dự án của pm_01 (dùng cho phạm vi của PM). */
    private void phanBoVaoDuAnCuaPm(int staffId) {
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationPercent(new BigDecimal("100.00"))
                .startDate(LocalDate.now().minusDays(10))
                .endDate(LocalDate.now().plusDays(60))
                .status("ACTIVE")
                .deleted(false)
                .build());
    }

    // ── UC-32: danh sách theo phạm vi vai trò ───────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | GET /conflicts | RM → 200 + toàn bộ vụ việc")
    void tc001_rmThayToanBo() throws Exception {
        vuViec(1, "DETECTED");
        vuViec(3, "DETECTED");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-002 — HR có quyền xem read-only (UCS §UC-32 rộng hơn SCR-20). */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-002 | GET /conflicts | HR → 200 + toàn bộ (read-only)")
    void tc002_hrXemDuoc() throws Exception {
        vuViec(1, "DETECTED");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-003 — TL chỉ thấy vụ việc của nhân sự trong team mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-003 | GET /conflicts | TL → chỉ vụ việc của team mình")
    void tc003_tlThayTeamMinh() throws Exception {
        vuViec(1, "DETECTED"); // staff_01, trong team
        vuViec(3, "DETECTED"); // pm_01, ngoài team

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].affectedStaffId").value(1));
    }

    /** TC-004 — PM chỉ thấy vụ việc của nhân sự đang làm trong dự án mình. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /conflicts | PM → chỉ vụ việc của người trong dự án mình")
    void tc004_pmThayNguoiTrongDuAn() throws Exception {
        vuViec(1, "DETECTED");
        vuViec(8, "DETECTED");
        phanBoVaoDuAnCuaPm(1); // chỉ staff_01 nằm trong dự án của pm_01

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].affectedStaffId").value(1));
    }

    /** TC-005 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-005 | GET /conflicts?status=ANALYSING | → 200 + lọc đúng")
    void tc005_locTheoTrangThai() throws Exception {
        vuViec(1, "DETECTED");
        vuViec(8, "ANALYSING");

        mvc.perform(get(EP).param("status", "ANALYSING"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-006 — Security: Staff không nằm trong 5 vai trò được xem danh sách. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-006 | GET /conflicts | sai role (STAFF) → 403")
    void tc006_staffKhongXemDanhSach() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /conflicts | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── chi tiết ────────────────────────────────────────────────────────

    /** TC-008 — Happy path: hồ sơ kèm danh sách phương án. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | GET /conflicts/{id} | → 200 + hồ sơ + phương án")
    void tc008_chiTiet() throws Exception {
        Long id = vuViec(1, "ANALYSING");
        phuongAn(id, "Pending");

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.caseId").value(id))
           .andExpect(jsonPath("$.affectedStaffName").value("Test Staff 01"))
           .andExpect(jsonPath("$.conflictType").value("OVER_ALLOCATION"))
           .andExpect(jsonPath("$.proposals.length()").value(1));
    }

    /**
     * TC-009 — Phạm vi dữ liệu ở tầng service: PM đúng vai trò nhưng nhân sự bị
     * ảnh hưởng không làm trong dự án nào của mình → chặn.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | GET /conflicts/{id} | PM ngoài cuộc → 403")
    void tc009_pmNgoaiCuoc() throws Exception {
        Long id = vuViec(8, "DETECTED");

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn không có quyền truy cập nội dung này"));
    }

    /** TC-010 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | GET /conflicts/9999 | không tồn tại → 404")
    void tc010_khongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy vụ việc xung đột"));
    }

    // ── timeline ────────────────────────────────────────────────────────

    /** TC-011 — Happy path: dải tải của nhân sự bị ảnh hưởng. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | GET /conflicts/{id}/timeline | → 200 + dải tải của người bị ảnh hưởng")
    void tc011_timeline() throws Exception {
        Long id = vuViec(1, "DETECTED");

        mvc.perform(get(EP + "/" + id + "/timeline"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.reservedSegments").exists())
           .andExpect(jsonPath("$.plannedSegments").exists());
    }

    /** TC-012 — Lỗi nghiệp vụ: khoảng thời gian đảo ngược. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-012 | GET /conflicts/{id}/timeline | to < from → 400")
    void tc012_khoangThoiGianNguoc() throws Exception {
        Long id = vuViec(1, "DETECTED");

        mvc.perform(get(EP + "/" + id + "/timeline")
                        .param("from", "2026-12-31").param("to", "2026-01-01"))
           .andExpect(status().isBadRequest());
    }

    /** TC-013 — Timeline của một nhân sự bất kỳ (TL xem trước tải ứng viên). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-013 | GET /conflicts/timeline/staff/1 | → 200")
    void tc013_timelineNhanSuBatKy() throws Exception {
        mvc.perform(get(EP + "/timeline/staff/1")
                        .param("from", "2026-01-01").param("to", "2026-06-30"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.fromDate").value("2026-01-01"));
    }

    /** TC-014 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-014 | GET /conflicts/timeline/staff/9999 | không tồn tại → 404")
    void tc014_nhanSuKhongTonTai() throws Exception {
        mvc.perform(get(EP + "/timeline/staff/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy nhân sự"));
    }

    // ── RM phân tích ────────────────────────────────────────────────────

    /** TC-015 — Happy path: DETECTED → ANALYSING. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-015 | POST /conflicts/{id}/analyse | DETECTED → 200 + ANALYSING")
    void tc015_batDauPhanTich() throws Exception {
        Long id = vuViec(1, "DETECTED");

        mvc.perform(post(EP + "/" + id + "/analyse")).andExpect(status().isOk());

        assertThat(conflictRepo.findById(id).orElseThrow().getStatus()).isEqualTo("ANALYSING");
    }

    /** TC-016 — Chuyển trạng thái sai: phân tích lần hai. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-016 | POST /analyse | đang ANALYSING → 400")
    void tc016_phanTichHaiLan() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/analyse"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Case chưa ở trạng thái DETECTED"));
    }

    /** TC-017 — Security: chỉ RM phân tích. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-017 | POST /analyse | sai role (TL) → 403")
    void tc017_saiRolePhanTich() throws Exception {
        Long id = vuViec(1, "DETECTED");

        mvc.perform(post(EP + "/" + id + "/analyse")).andExpect(status().isForbidden());
    }

    // ── UC-34: đề xuất phương án ────────────────────────────────────────

    /** TC-018 — Happy path: 1 trong 4 vai trò đề xuất phương án. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-018 | POST /conflicts/{id}/proposals | case ANALYSING → 200 + phương án Pending")
    void tc018_deXuatPhuongAn() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/proposals").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"optionType":"REDUCE_ALLOCATION","description":"Giam xuong 50%"}
                                 """))
           .andExpect(status().isOk());

        assertThat(proposalRepo.count()).isEqualTo(1);
    }

    /** TC-019 — Case chưa được RM phân tích thì chưa đề xuất được. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-019 | POST /proposals | case còn DETECTED → 400")
    void tc019_deXuatKhiChuaPhanTich() throws Exception {
        Long id = vuViec(1, "DETECTED");

        mvc.perform(post(EP + "/" + id + "/proposals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionType\":\"REDUCE_ALLOCATION\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Case phải ở trạng thái ANALYSING để đề xuất phương án"));
    }

    /** TC-020 — Input Validation. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-020 | POST /proposals | thiếu optionType → 400")
    void tc020_thieuOptionType() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/proposals").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-021 — Security: Staff không đề xuất phương án. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-021 | POST /proposals | sai role (STAFF) → 403")
    void tc021_saiRoleDeXuat() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/proposals").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionType\":\"REDUCE_ALLOCATION\"}"))
           .andExpect(status().isForbidden());
    }

    // ── UC-35: bỏ phiếu ─────────────────────────────────────────────────

    /**
     * TC-022 — Happy path. Phiếu UI dùng APPROVE/REJECT nhưng DB lưu
     * AGREE/DISAGREE (ràng buộc {@code chk_vote_decision}) — service tự ánh xạ,
     * đây là chỗ dễ sai nếu ai đó viết thẳng giá trị UI xuống DB.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-022 | POST /proposals/{id}/vote | APPROVE → 200 + DB lưu AGREE")
    void tc022_boPhieu() throws Exception {
        Long caseId = vuViec(1, "ANALYSING");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"comment\":\"Hop ly\"}"))
           .andExpect(status().isOk());

        var votes = voteRepo.findByProposal_ProposalId(proposalId);
        assertThat(votes).hasSize(1);
        assertThat(votes.get(0).getDecision())
                .as("UI gửi APPROVE, DB phải lưu AGREE")
                .isEqualTo("AGREE");
    }

    /** TC-023 — Không được bỏ phiếu hai lần cho cùng một phương án. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-023 | POST /vote | bỏ phiếu lần 2 → 409")
    void tc023_boPhieuHaiLan() throws Exception {
        Long caseId = vuViec(1, "ANALYSING");
        Long proposalId = phuongAn(caseId, "Pending");
        String body = "{\"decision\":\"APPROVE\"}";

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isOk());

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Bạn đã bầu cho phương án này rồi"));
    }

    /** TC-024 — Vụ việc đã đóng thì khoá bỏ phiếu. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-024 | POST /vote | vụ việc đã CLOSED → 409")
    void tc024_boPhieuKhiDaDong() throws Exception {
        Long caseId = vuViec(1, "CLOSED");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Conflict đã kết thúc — không thể bầu thêm"));
    }

    /**
     * TC-025 — <b>LỆCH (B-15).</b> Javadoc của {@code castVote} ghi "voting bị khoá
     * khi conflict đã Resolved/Escalated/Closed", nhưng điều kiện chặn chỉ liệt kê
     * {@code CLOSED} và {@code RAISING}. Vụ việc bị RM đẩy lên Giám đốc qua
     * {@code EscalationController} mang trạng thái {@code "Escalated"} — không khớp
     * chuỗi nào, nên vẫn bỏ phiếu được.
     *
     * <p>Test khẳng định hành vi HIỆN TẠI (200). Sửa xong sẽ đỏ → đổi thành 409.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-025 | POST /vote | LỆCH: vụ việc Escalated vẫn bỏ phiếu được (B-15)")
    void tc025_vanBoPhieuDuocKhiDaEscalated() throws Exception {
        Long caseId = vuViec(1, "Escalated");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk());
    }

    /** TC-026 — Input Validation. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-026 | POST /vote | decision=MAYBE → 400")
    void tc026_decisionKhongHopLe() throws Exception {
        Long proposalId = phuongAn(vuViec(1, "ANALYSING"), "Pending");

        mvc.perform(post(EP + "/proposals/" + proposalId + "/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision").value("decision phải là APPROVE hoặc REJECT"));
    }

    /** TC-027 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-027 | POST /proposals/9999/vote | phương án không tồn tại → 404")
    void tc027_phuongAnKhongTonTai() throws Exception {
        mvc.perform(post(EP + "/proposals/9999/vote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isNotFound());
    }

    // ── PM/TL phản hồi phương án (luồng song song với vote) ─────────────

    /** TC-028 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-028 | PATCH /{caseId}/proposals/{id}/respond | Accept → 200 + Accepted")
    void tc028_phanHoiPhuongAn() throws Exception {
        Long caseId = vuViec(1, "ANALYSING");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(patch(EP + "/" + caseId + "/proposals/" + proposalId + "/respond")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"Accept\",\"counterComment\":\"Dong y\"}"))
           .andExpect(status().isOk());

        assertThat(proposalRepo.findById(proposalId).orElseThrow().getResponseStatus())
                .isEqualTo("Accepted");
    }

    /** TC-029 — Vụ việc đã đóng thì không phản hồi được nữa. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-029 | PATCH /respond | vụ việc CLOSED → 409")
    void tc029_phanHoiKhiDaDong() throws Exception {
        Long caseId = vuViec(1, "CLOSED");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(patch(EP + "/" + caseId + "/proposals/" + proposalId + "/respond")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"Accept\"}"))
           .andExpect(status().isConflict());
    }

    /** TC-030 — Security: RM không dùng luồng respond (RM chốt bằng /close). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-030 | PATCH /respond | sai role (RM) → 403")
    void tc030_saiRolePhanHoi() throws Exception {
        Long caseId = vuViec(1, "ANALYSING");
        Long proposalId = phuongAn(caseId, "Pending");

        mvc.perform(patch(EP + "/" + caseId + "/proposals/" + proposalId + "/respond")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"Accept\"}"))
           .andExpect(status().isForbidden());
    }

    // ── UC-37: RM chốt vụ việc ──────────────────────────────────────────

    /** TC-031 — Happy path: đóng khi mọi phương án đã được phản hồi. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-031 | POST /conflicts/{id}/close | RESOLVE → 200 + CLOSED")
    void tc031_dongVuViec() throws Exception {
        Long id = vuViec(1, "ANALYSING");
        phuongAn(id, "Accepted");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESOLVE\"}"))
           .andExpect(status().isOk());

        assertThat(conflictRepo.findById(id).orElseThrow().getStatus()).isEqualTo("CLOSED");
    }

    /** TC-032 — Còn phương án chưa ai phản hồi thì chưa đóng được. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-032 | POST /close | còn phương án Pending → 409")
    void tc032_conPhuongAnChuaPhanHoi() throws Exception {
        Long id = vuViec(1, "ANALYSING");
        phuongAn(id, "Pending");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESOLVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Còn đề xuất chưa được phản hồi"));
    }

    /** TC-033 — Cờ force cho phép đóng dù còn phương án treo. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-033 | POST /close | force=true → 200 dù còn phương án Pending")
    void tc033_dongCuongBuc() throws Exception {
        Long id = vuViec(1, "ANALYSING");
        phuongAn(id, "Pending");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESOLVE\",\"force\":true}"))
           .andExpect(status().isOk());

        assertThat(conflictRepo.findById(id).orElseThrow().getStatus()).isEqualTo("CLOSED");
    }

    /** TC-034 — ESCALATE chuyển vụ việc sang RAISING (chờ trình Giám đốc). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-034 | POST /close | ESCALATE → 200 + RAISING")
    void tc034_dayLenGiamDoc() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"ESCALATE\"}"))
           .andExpect(status().isOk());

        assertThat(conflictRepo.findById(id).orElseThrow().getStatus()).isEqualTo("RAISING");
    }

    /** TC-035 — Input Validation: action ngoài RESOLVE/ESCALATE. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-035 | POST /close | action=DELETE → 400")
    void tc035_actionKhongHopLe() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"DELETE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Thao tác không hợp lệ"));
    }

    /** TC-036 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-036 | POST /close | sai role (DIRECTOR) → 403")
    void tc036_saiRoleDong() throws Exception {
        Long id = vuViec(1, "ANALYSING");

        mvc.perform(post(EP + "/" + id + "/close").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESOLVE\"}"))
           .andExpect(status().isForbidden());
    }

    // ── Staff tự báo cáo ────────────────────────────────────────────────

    /** TC-037 — Happy path: Staff tự báo xung đột của chính mình. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-037 | POST /conflicts/raise-flag | → 200 + DETECTED + gắn tiền tố nguồn báo cáo")
    void tc037_staffTuBaoCao() throws Exception {
        mvc.perform(post(EP + "/raise-flag").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"conflictType":"SCHEDULE_OVERLAP","description":"Trung lich 2 du an"}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("DETECTED"))
           .andExpect(jsonPath("$.affectedStaffId").value(1))
           .andExpect(jsonPath("$.conflictType").value("SCHEDULE_OVERLAP"));

        assertThat(conflictRepo.count()).isEqualTo(1);
    }

    /**
     * TC-038 — Loại xung đột ngoài danh sách KHÔNG bị chặn mà tự quy về OTHER:
     * chủ ý để nhân viên vẫn báo cáo được thay vì bị chặn ở bước nhập liệu.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-038 | POST /raise-flag | loại lạ → 200 + tự quy về OTHER")
    void tc038_loaiLaQuyVeOther() throws Exception {
        mvc.perform(post(EP + "/raise-flag").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conflictType\":\"KHONG_BIET\",\"description\":\"Co van de\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.conflictType").value("OTHER"));
    }

    /** TC-039 — Input Validation. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-039 | POST /raise-flag | thiếu mô tả → 400")
    void tc039_thieuMoTa() throws Exception {
        mvc.perform(post(EP + "/raise-flag").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conflictType\":\"OTHER\",\"description\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-040 — Security: chỉ Staff dùng raise-flag. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-040 | POST /raise-flag | sai role (RM) → 403")
    void tc040_saiRoleBaoCao() throws Exception {
        mvc.perform(post(EP + "/raise-flag").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conflictType\":\"OTHER\",\"description\":\"Co van de\"}"))
           .andExpect(status().isForbidden());
    }

    // ── dashboard RM ────────────────────────────────────────────────────

    /** TC-041 — Thẻ số liệu trang chủ RM. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-041 | GET /conflicts/dashboard/stats | → 200 + đủ chỉ số")
    void tc041_dashboardStats() throws Exception {
        vuViec(1, "DETECTED");

        mvc.perform(get(EP + "/dashboard/stats"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalUtilization").exists());
    }

    /** TC-042 — Danh sách nguồn lực trên trang chủ RM. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-042 | GET /conflicts/dashboard/resource-pool | → 200 + 8 nhân sự")
    void tc042_dashboardResourcePool() throws Exception {
        mvc.perform(get(EP + "/dashboard/resource-pool"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(8));
    }

    /** TC-043 — Vụ việc gần đây. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-043 | GET /conflicts/dashboard/recent-conflicts | → 200")
    void tc043_dashboardRecentConflicts() throws Exception {
        vuViec(1, "DETECTED");

        mvc.perform(get(EP + "/dashboard/recent-conflicts"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-044 — Báo cáo chờ xử lý. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-044 | GET /conflicts/dashboard/pending-reports | → 200 + []")
    void tc044_dashboardPendingReports() throws Exception {
        mvc.perform(get(EP + "/dashboard/pending-reports"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-045 — Security: 4 endpoint dashboard chỉ dành cho RM. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-045 | GET /conflicts/dashboard/stats | sai role (DIRECTOR) → 403")
    void tc045_dashboardSaiRole() throws Exception {
        mvc.perform(get(EP + "/dashboard/stats")).andExpect(status().isForbidden());
    }

    /**
     * TC-046 — <b>LỆCH (B-02).</b> Nhân sự bị phân bổ 200% (hai dòng 100% trùng
     * thời gian) nhưng {@code /analysis} vẫn báo tổng tải 0 và không có
     * ConflictCase nào được sinh — phép tính đỉnh tải chỉ đọc bảng task, bỏ qua
     * hoàn toàn bảng allocation.
     *
     * <p>Đây là lý do gốc khiến toàn bộ module này chỉ chạy được khi có người tạo
     * xung đột thủ công. Sửa xong thì {@code totalAllocation} phải ra 200.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-046 | GET /conflicts/analysis/staff/1 | LỆCH: phân bổ 200% vẫn báo tải 0 (B-02)")
    void tc046_phanTichKhongTinhPhanBo() throws Exception {
        phanBoVaoDuAnCuaPm(1);
        phanBoVaoDuAnCuaPm(1);

        mvc.perform(get(EP + "/analysis/staff/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.assignments.length()").value(2))
           .andExpect(jsonPath("$.totalAllocation").value(0));

        assertThat(conflictRepo.count())
                .as("không có ConflictCase nào được sinh dù đã quá tải 200%")
                .isZero();
    }
}
