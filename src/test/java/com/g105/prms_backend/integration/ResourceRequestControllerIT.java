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

import com.g105.prms_backend.model.entity.HiringRequest;
import com.g105.prms_backend.repository.HiringRequestRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_ResourceRequestController (RM xin bổ sung headcount, Director duyệt).
 *
 * <p>Bảng dữ liệu dùng chung với module Hiring: một Resource Request thực chất là
 * một bản ghi {@code hiring_request}. Bảng đó không có cột riêng cho
 * title/priority/neededBy/skill nên service gộp hết vào trường {@code reason} —
 * TC-004 kiểm đúng quy ước gộp này, vì FE đang parse ngược lại từ đó.</p>
 *
 * <p>Vòng đời: tạo mới đã là PENDING luôn (không có giai đoạn DRAFT), RM sửa hoặc
 * thu hồi khi Director chưa quyết, thu hồi thì thành CANCELLED.</p>
 *
 * <p>Lưu ý về kiểm tra đầu vào: {@code CreateResourceRequestRequest} KHÔNG có
 * annotation validation nào và controller cũng không khai {@code @Valid} — nên
 * không có ca 400 nào ở đây, xem TC-005.</p>
 */
class ResourceRequestControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/resource-requests";

    @Autowired
    private HiringRequestRepository hiringRepo;

    @Autowired
    private JobPositionRepository jobPositionRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String body(int headcount) {
        return """
               {"title":"Can them Backend Dev","headcount":%d,"priority":"high",
                "neededBy":"2026-12-01","justification":"Du an gap",
                "skills":[{"skillName":"Java","level":"Senior","quantity":1}]}
               """.formatted(headcount);
    }

    /** Phiếu của một người khác (hr_01, staff_id=5) — dùng cho ca "không phải của bạn". */
    private Long phieuCuaNguoiKhac() {
        return luuPhieu(5, "PENDING");
    }

    private Long luuPhieu(int rmStaffId, String status) {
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
    @DisplayName("TC-001 | GET /resource-requests | RM → 200 + [] (seed chưa có phiếu)")
    void tc001_danhSachRong() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — Director cũng đọc được (là người duyệt). */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /resource-requests | Director → 200")
    void tc002_directorDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isOk());
    }

    /** TC-003 — Lọc theo trạng thái. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-003 | GET /resource-requests?status=PENDING | → 200 + lọc đúng")
    void tc003_locTheoTrangThai() throws Exception {
        luuPhieu(4, "PENDING");
        luuPhieu(4, "APPROVED");

        mvc.perform(get(EP).param("status", "PENDING"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(get(EP).param("status", "ALL"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-004 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /resource-requests | sai role (PM) → 403")
    void tc004_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-005 — NFR-SEC01. */
    @Test
    @DisplayName("TC-005 | GET /resource-requests | không có phiên → 401")
    void tc005_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── tạo phiếu ───────────────────────────────────────────────────────

    /**
     * TC-006 — Happy path. Phiếu mới vào thẳng PENDING (không có DRAFT), và các
     * trường không có cột riêng bị gộp vào {@code reason} theo đúng khuôn cố định.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-006 | POST /resource-requests | hợp lệ → 200 + PENDING + gộp thông tin vào reason")
    void tc006_taoPhieu() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(3)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.quantity").value(3))
           .andExpect(jsonPath("$.requestedByName").value("Test Resource Manager"))
           .andExpect(jsonPath("$.reason").value(org.hamcrest.Matchers.containsString("Ưu tiên: HIGH")))
           .andExpect(jsonPath("$.reason").value(org.hamcrest.Matchers.containsString("Skill: Java (Senior)")));

        assertThat(hiringRepo.count()).isEqualTo(1);
    }

    /**
     * TC-007 — Không có tầng kiểm tra đầu vào: DTO không khai annotation nào và
     * controller không dùng {@code @Valid}, nên gửi body rỗng vẫn tạo được phiếu —
     * headcount 0 được nâng lên 1 và vị trí công việc được đoán từ danh mục.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-007 | POST /resource-requests | body rỗng → 200 (endpoint không kiểm tra đầu vào)")
    void tc007_khongKiemTraDauVao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.quantity").value(1))
           .andExpect(jsonPath("$.jobPositionName").value("Developer"));
    }

    /** TC-008 — Boundary: headcount âm cũng bị nâng về 1 chứ không báo lỗi. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | POST /resource-requests | headcount = -5 → 200 + quantity = 1")
    void tc008_headcountAm() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(-5)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.quantity").value(1));
    }

    /** TC-009 — Vị trí công việc chỉ định tường minh nhưng không tồn tại. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-009 | POST /resource-requests | jobPositionId=9999 → 404")
    void tc009_viTriKhongTonTai() throws Exception {
        String body = body(1).replace("\"headcount\":1", "\"headcount\":1,\"jobPositionId\":9999");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy vị trí công việc"));
    }

    /**
     * TC-010 — Danh mục vị trí công việc rỗng thì không tạo được phiếu: service
     * cần ít nhất một vị trí để gán. Tắt vị trí DEV duy nhất trong seed để dựng
     * tình huống này.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | POST /resource-requests | danh mục vị trí rỗng → 409")
    void tc010_danhMucRong() throws Exception {
        var dev = jobPositionRepo.findById(1).orElseThrow();
        dev.setActive(false);
        jobPositionRepo.save(dev);

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isConflict());
    }

    /** TC-011 — Security: Director duyệt phiếu nhưng không tự tạo phiếu. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-011 | POST /resource-requests | Director → 403 (chỉ RM lập phiếu)")
    void tc011_directorKhongTaoDuoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body(1)))
           .andExpect(status().isForbidden());
    }

    // ── sửa phiếu ───────────────────────────────────────────────────────

    /** TC-012 — Happy path: sửa được khi Director chưa quyết. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-012 | PUT /resource-requests/{id} | đang PENDING → 200 + DB đổi")
    void tc012_suaPhieu() throws Exception {
        Long id = luuPhieu(4, "PENDING");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(5)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.quantity").value(5));

        assertThat(hiringRepo.findById(id).orElseThrow().getQuantity()).isEqualTo(5);
    }

    /** TC-013 — Director đã quyết thì khoá sửa. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-013 | PUT /resource-requests/{id} | đã APPROVED → 409")
    void tc013_suaPhieuDaDuyet() throws Exception {
        Long id = luuPhieu(4, "APPROVED");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(5)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ sửa được yêu cầu đang chờ Director duyệt (PENDING)."));
    }

    /** TC-014 — Phạm vi dữ liệu: chỉ sửa được phiếu do chính mình lập. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-014 | PUT /resource-requests/{id} | phiếu của người khác → 403")
    void tc014_suaPhieuNguoiKhac() throws Exception {
        Long id = phieuCuaNguoiKhac();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(5)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn chỉ sửa được yêu cầu do chính mình tạo"));
    }

    /** TC-015 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-015 | PUT /resource-requests/9999 | không tồn tại → 404")
    void tc015_suaKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON).content(body(1)))
           .andExpect(status().isNotFound());
    }

    // ── gửi / thu hồi ───────────────────────────────────────────────────

    /**
     * TC-016 — {@code /submit} là endpoint giữ chỗ: bảng không có giai đoạn DRAFT
     * nên phiếu tạo ra đã PENDING sẵn. Endpoint chỉ kiểm tra tồn tại rồi trả 200,
     * KHÔNG đổi trạng thái. Giữ lại để không phá FE hiện có.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-016 | POST /{id}/submit | → 200 + trạng thái GIỮ NGUYÊN PENDING")
    void tc016_submitLaNoOp() throws Exception {
        Long id = luuPhieu(4, "PENDING");

        mvc.perform(post(EP + "/" + id + "/submit")).andExpect(status().isOk());

        assertThat(hiringRepo.findById(id).orElseThrow().getStatus()).isEqualTo("PENDING");
    }

    /** TC-017 — Vẫn phải báo lỗi khi phiếu không tồn tại. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-017 | POST /9999/submit | không tồn tại → 404")
    void tc017_submitKhongTonTai() throws Exception {
        mvc.perform(post(EP + "/9999/submit")).andExpect(status().isNotFound());
    }

    /** TC-018 — Happy path: thu hồi phiếu chờ duyệt. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-018 | POST /{id}/recall | đang PENDING → 200 + CANCELLED")
    void tc018_thuHoi() throws Exception {
        Long id = luuPhieu(4, "PENDING");

        mvc.perform(post(EP + "/" + id + "/recall")).andExpect(status().isOk());

        assertThat(hiringRepo.findById(id).orElseThrow().getStatus()).isEqualTo("CANCELLED");
    }

    /**
     * TC-019 — Không thu hồi được phiếu Director đã duyệt. Ràng buộc này nằm ở
     * service chứ không chỉ ở việc FE ẩn nút — gọi thẳng API vẫn phải bị chặn.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-019 | POST /{id}/recall | đã APPROVED → 409 + trạng thái không đổi")
    void tc019_thuHoiPhieuDaDuyet() throws Exception {
        Long id = luuPhieu(4, "APPROVED");

        mvc.perform(post(EP + "/" + id + "/recall"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ thu hồi được yêu cầu đang ở trạng thái chờ duyệt (PENDING)."));

        assertThat(hiringRepo.findById(id).orElseThrow().getStatus()).isEqualTo("APPROVED");
    }

    /** TC-020 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-020 | POST /9999/recall | không tồn tại → 404")
    void tc020_thuHoiKhongTonTai() throws Exception {
        mvc.perform(post(EP + "/9999/recall")).andExpect(status().isNotFound());
    }

    /** TC-021 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-021 | POST /{id}/recall | Director → 403 (chỉ RM thu hồi phiếu của mình)")
    void tc021_directorKhongThuHoi() throws Exception {
        Long id = luuPhieu(4, "PENDING");

        mvc.perform(post(EP + "/" + id + "/recall")).andExpect(status().isForbidden());
    }
}
