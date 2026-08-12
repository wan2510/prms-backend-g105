package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_HiringRequirementController (UC-49/50/51, FT-17/SCR-25).
 *
 * <p>Ba vai trò nối tiếp nhau trên cùng một phiếu:
 * RM lập (PENDING) → Director quyết (APPROVED/REJECTED) → HR đánh dấu tuyển đủ
 * (FULFILLED). Mỗi bước chỉ mở cho đúng một vai trò, và bước sau chỉ chạy được
 * khi bước trước đã xong.</p>
 *
 * <p>Phạm vi đọc suy từ vai trò: RM chỉ thấy phiếu do chính mình lập, HR và
 * Director thấy toàn bộ (TC-002/TC-003).</p>
 *
 * <p>Bảng dữ liệu là {@code hiring_request} — dùng chung với
 * {@code ResourceRequestController}. Hai controller cùng ghi vào một bảng nhưng
 * khác luật kiểm tra đầu vào: bên kia không validate gì, bên này validate chặt.</p>
 */
class HiringRequirementControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/hiring-requirements";

    @Autowired
    private HiringRequestRepository hiringRepo;

    @Autowired
    private JobPositionRepository jobPositionRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String body(int headcount, String kyNang) {
        return """
               {"title":"Tuyen Backend Dev","jobPositionId":1,"jobLevelId":1,
                "headcount":%d,"justification":"Du an moi can nguoi","priority":"HIGH",
                "skills":[{"skillName":"%s","level":"Senior","quantity":1}]}
               """.formatted(headcount, kyNang);
    }

    private Long phieu(int rmStaffId, String status) {
        return hiringRepo.save(HiringRequest.builder()
                .requestedByRm(staffRepo.findById(rmStaffId).orElseThrow())
                .jobPosition(jobPositionRepo.findById(1).orElseThrow())
                .quantity(2)
                .reason("Phieu co san")
                .status(status)
                .build()).getHiringRequestId();
    }

    // ── đọc ─────────────────────────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | GET /hiring-requirements | RM → 200 + [] (seed chưa có phiếu)")
    void tc001_danhSachRong() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — Phạm vi dữ liệu: RM chỉ thấy phiếu do chính mình lập. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-002 | GET /hiring-requirements | RM → chỉ phiếu của mình")
    void tc002_rmChiThayCuaMinh() throws Exception {
        phieu(4, "PENDING"); // rm_01
        phieu(5, "PENDING"); // người khác

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-003 — Director và HR thấy toàn bộ phiếu để duyệt / theo dõi tuyển dụng. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-003 | GET /hiring-requirements | Director → thấy cả 2 phiếu")
    void tc003_directorThayToanBo() throws Exception {
        phieu(4, "PENDING");
        phieu(5, "PENDING");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-004 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-004 | GET /hiring-requirements?status=APPROVED | → 200 + lọc đúng")
    void tc004_locTheoTrangThai() throws Exception {
        phieu(4, "PENDING");
        phieu(4, "APPROVED");

        mvc.perform(get(EP).param("status", "APPROVED"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-005 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | GET /hiring-requirements | sai role (PM) → 403")
    void tc005_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-006 — NFR-SEC01. */
    @Test
    @DisplayName("TC-006 | GET /hiring-requirements | không có phiên → 401")
    void tc006_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── UC-49: RM lập phiếu ─────────────────────────────────────────────

    /** TC-007 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-007 | POST /hiring-requirements | hợp lệ → 201 + PENDING")
    void tc007_lapPhieu() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(3, "Java")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.quantity").value(3))
           .andExpect(jsonPath("$.jobPositionName").value("Developer"));

        assertThat(hiringRepo.count()).isEqualTo(1);
    }

    /** TC-008 — Input Validation: bắt buộc có lý do. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | POST /hiring-requirements | thiếu justification → 400")
    void tc008_thieuLyDo() throws Exception {
        String body = body(1, "Java").replace("\"Du an moi can nguoi\"", "\"\"");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.justification")
                   .value("Justification is required to submit a hiring request."));
    }

    /** TC-009 — Boundary: số lượng phải là số nguyên dương. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-009 | POST /hiring-requirements | headcount = 0 → 400")
    void tc009_soLuongBangKhong() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(0, "Java")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.headcount").value("Số lượng phải là số nguyên dương"));
    }

    /** TC-010 — UC-49 BR-01: bắt buộc có ít nhất một kỹ năng. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | POST /hiring-requirements | skills rỗng → 400 (BR-01)")
    void tc010_khongCoKyNang() throws Exception {
        String body = body(1, "Java")
                .replaceAll("\"skills\":\\[[^]]*]", "\"skills\":[]");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.skills").value("Chọn ít nhất một kỹ năng yêu cầu"));
    }

    /** TC-011 — Kỹ năng phải khớp từ điển đang hoạt động (so theo tên). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | POST /hiring-requirements | kỹ năng ngoài từ điển → 404")
    void tc011_kyNangNgoaiTuDien() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, "COBOL")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Kỹ năng không tồn tại trong từ điển: COBOL"));
    }

    /** TC-012 — Vị trí công việc không tồn tại. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-012 | POST /hiring-requirements | jobPositionId=9999 → 404")
    void tc012_viTriKhongTonTai() throws Exception {
        String body = body(1, "Java").replace("\"jobPositionId\":1", "\"jobPositionId\":9999");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy vị trí công việc"));
    }

    /**
     * TC-013 — UC-49 AF-02: đã có phiếu PENDING cho cùng vị trí thì cảnh báo trùng.
     * Đây là cảnh báo có thể vượt qua, không phải chặn cứng — xem TC-014.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-013 | POST /hiring-requirements | trùng vị trí đang chờ → 409 (AF-02)")
    void tc013_trungViTri() throws Exception {
        phieu(4, "PENDING");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, "Java")))
           .andExpect(status().isConflict());
    }

    /** TC-014 — Xác nhận có chủ đích thì vẫn tạo được phiếu trùng. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-014 | POST /hiring-requirements | confirmDuplicate=true → 201")
    void tc014_xacNhanTrungCoChuDich() throws Exception {
        phieu(4, "PENDING");
        String body = body(1, "Java").replace("\"priority\":\"HIGH\"",
                "\"priority\":\"HIGH\",\"confirmDuplicate\":true");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isCreated());

        assertThat(hiringRepo.count()).isEqualTo(2);
    }

    /** TC-015 — Security: chỉ RM lập phiếu. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-015 | POST /hiring-requirements | sai role (HR) → 403")
    void tc015_saiRoleLap() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1, "Java")))
           .andExpect(status().isForbidden());
    }

    // ── RM sửa phiếu ────────────────────────────────────────────────────

    /** TC-016 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-016 | PUT /hiring-requirements/{id} | đang PENDING → 200 + DB đổi")
    void tc016_suaPhieu() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(7, "Java")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.quantity").value(7));

        assertThat(hiringRepo.findById(id).orElseThrow().getQuantity()).isEqualTo(7);
    }

    /** TC-017 — Director đã quyết thì khoá sửa. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-017 | PUT /hiring-requirements/{id} | đã APPROVED → 409")
    void tc017_suaPhieuDaDuyet() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(7, "Java")))
           .andExpect(status().isConflict());
    }

    /** TC-018 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-018 | PUT /hiring-requirements/{id} | phiếu của người khác → 403")
    void tc018_suaPhieuNguoiKhac() throws Exception {
        Long id = phieu(5, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(7, "Java")))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn chỉ sửa được yêu cầu do chính mình tạo"));
    }

    // ── UC-50: Director quyết định ──────────────────────────────────────

    /** TC-019 — Happy path: duyệt. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-019 | PATCH /{id}/decision | APPROVED → 200 + ghi người duyệt")
    void tc019_directorDuyet() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"reason\":\"Dong y bo sung\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("APPROVED"))
           .andExpect(jsonPath("$.decisionReason").value("Dong y bo sung"))
           .andExpect(jsonPath("$.decidedAt").isNotEmpty());
    }

    /** TC-020 — Happy path: từ chối. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-020 | PATCH /decision | REJECTED → 200 + REJECTED")
    void tc020_directorTuChoi() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECTED\",\"reason\":\"Chua co ngan sach\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    /** TC-021 — Input Validation: decision ngoài bộ giá trị. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-021 | PATCH /decision | decision=MAYBE → 400")
    void tc021_decisionKhongHopLe() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.decision").value("decision phải là APPROVED hoặc REJECTED"));
    }

    /** TC-022 — UC-50 BR-01: chỉ quyết định được phiếu đang chờ. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-022 | PATCH /decision | phiếu đã APPROVED → 409")
    void tc022_quyetDinhHaiLan() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECTED\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Yêu cầu này đã được quyết định trước đó."));
    }

    /** TC-023 — Security: RM lập phiếu nhưng không tự duyệt được. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-023 | PATCH /decision | RM → 403 (không tự duyệt phiếu của mình)")
    void tc023_rmKhongTuDuyet() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\"}"))
           .andExpect(status().isForbidden());
    }

    /** TC-024 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-024 | PATCH /hiring-requirements/9999/decision | không tồn tại → 404")
    void tc024_khongTonTai() throws Exception {
        mvc.perform(patch(EP + "/9999/decision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\"}"))
           .andExpect(status().isNotFound());
    }

    // ── FT-17: HR cập nhật tiến độ tuyển dụng ───────────────────────────

    /** TC-025 — Happy path: HR đánh dấu đã tuyển đủ. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-025 | PATCH /{id}/hr-status | phiếu APPROVED → 200 + FULFILLED")
    void tc025_hrDanhDauTuyenDu() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(patch(EP + "/" + id + "/hr-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FULFILLED\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("FULFILLED"));
    }

    /** TC-026 — Thứ tự bắt buộc: Director phải duyệt trước khi HR cập nhật. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-026 | PATCH /hr-status | phiếu còn PENDING → 409")
    void tc026_chuaDuyetDaCapNhat() throws Exception {
        Long id = phieu(4, "PENDING");

        mvc.perform(patch(EP + "/" + id + "/hr-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FULFILLED\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ cập nhật được khi yêu cầu đã được Director duyệt (APPROVED)"));
    }

    /**
     * TC-027 — DTO cho phép CANCELLED nhưng service chỉ nhận FULFILLED: ràng buộc
     * DB {@code chk_hrq_status} không có INPROGRESS, và huỷ phiếu đi theo luồng
     * riêng của RM. Hai tầng kiểm tra lệch nhau nên phải test cả hai.
     */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-027 | PATCH /hr-status | status=CANCELLED qua được @Pattern nhưng service chặn → 400")
    void tc027_chiNhanFulfilled() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(patch(EP + "/" + id + "/hr-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ có thể đánh dấu FULFILLED (đã tuyển đủ) sau khi Director duyệt"));
    }

    /** TC-028 — Input Validation. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-028 | PATCH /hr-status | status=DONE → 400 (@Pattern chặn)")
    void tc028_statusNgoaiPattern() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(patch(EP + "/" + id + "/hr-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.status").value("status không hợp lệ"));
    }

    /** TC-029 — Security: Director duyệt nhưng không cập nhật tiến độ tuyển. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-029 | PATCH /hr-status | sai role (DIRECTOR) → 403")
    void tc029_saiRoleCapNhat() throws Exception {
        Long id = phieu(4, "APPROVED");

        mvc.perform(patch(EP + "/" + id + "/hr-status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FULFILLED\"}"))
           .andExpect(status().isForbidden());
    }
}
