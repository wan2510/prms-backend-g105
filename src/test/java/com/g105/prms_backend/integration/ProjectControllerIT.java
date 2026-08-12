package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_ProjectController (FT-21/FT-29, SCR-27 Project List).
 *
 * <p>Seed chỉ có 1 dự án (id=1) do pm_01 (staff_id=3) sở hữu. Để kiểm được luật
 * "PM chỉ thấy dự án của mình", các test cần thêm một dự án của người khác —
 * dựng thẳng qua repository ({@link #duAnCuaNguoiKhac()}) chứ không qua API, vì
 * hệ thống không có đường để PM này tạo dự án cho PM kia.</p>
 *
 * <p>Ghi chú lệch docs↔code phát hiện khi viết test: SCR-27 cho Director xem
 * read-only, nhưng {@code @PreAuthorize} cấp class chỉ mở {@code GET /} cho
 * DIRECTOR — {@code GET /{id}} thì không. Director xem được danh sách nhưng mở
 * chi tiết một dự án lại bị 403. TC-007 ghi nhận đúng hành vi hiện tại.</p>
 */
class ProjectControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/pm/projects";

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    /** Dự án do rm_01 (staff_id=4) sở hữu — pm_01 không được đụng vào. */
    private Long duAnCuaNguoiKhac() {
        Project p = Project.builder()
                .projectName("Du An Cua Nguoi Khac")
                .ownerPm(staffRepo.findById(4).orElseThrow())
                .status("ACTIVE")
                .deleted(false)
                .build();
        return projectRepo.save(p).getProjectId();
    }

    /** Dự án của chính pm_01, có sẵn lịch — dùng cho ca cập nhật một phần. */
    private Long duAnCuaToiCoLich() {
        Project p = Project.builder()
                .projectName("Du An Co Lich")
                .ownerPm(staffRepo.findById(3).orElseThrow())
                .status("ACTIVE")
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .deleted(false)
                .build();
        return projectRepo.save(p).getProjectId();
    }

    // ── SCR-27: danh sách ───────────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /pm/projects | PM → 200 + dự án mình sở hữu")
    void tc001_danhSachCuaPm() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].projectName").value("Test Project Alpha"))
           .andExpect(jsonPath("$[0].ownerPmId").value(3));
    }

    /**
     * TC-002 — Phạm vi dữ liệu: có 2 dự án trong hệ thống nhưng PM vẫn chỉ thấy 1.
     * Đây là luật lọc nằm trong service, không phải ở tầng phân quyền.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /pm/projects | có dự án của PM khác → PM vẫn chỉ thấy 1")
    void tc002_khongThayDuAnNguoiKhac() throws Exception {
        duAnCuaNguoiKhac();

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-003 — SCR-27: Director xem read-only TOÀN BỘ dự án. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-003 | GET /pm/projects | Director → 200 + thấy cả 2 dự án")
    void tc003_directorThayTatCa() throws Exception {
        duAnCuaNguoiKhac();

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-004 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-004 | GET /pm/projects | sai role (TL) → 403")
    void tc004_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-005 — NFR-SEC01. */
    @Test
    @DisplayName("TC-005 | GET /pm/projects | không có phiên → 401")
    void tc005_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── chi tiết ────────────────────────────────────────────────────────

    /** TC-006 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /pm/projects/1 | dự án của mình → 200")
    void tc006_chiTiet() throws Exception {
        mvc.perform(get(EP + "/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.projectId").value(1))
           .andExpect(jsonPath("$.ownerPmName").value("Test Project Manager"));
    }

    /**
     * TC-007 — Lệch docs: SCR-27 nói Director xem read-only, nhưng chi tiết
     * không mở cho DIRECTOR (chỉ {@code GET /} có @PreAuthorize riêng). Test ghi
     * nhận hành vi hiện tại là 403 — cần BA/BE chốt lại xem đây có phải chủ ý.
     */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-007 | GET /pm/projects/1 | Director → 403 (xem được list nhưng không xem được chi tiết)")
    void tc007_directorKhongXemDuocChiTiet() throws Exception {
        mvc.perform(get(EP + "/1")).andExpect(status().isForbidden());
    }

    /** TC-008 — Phạm vi dữ liệu: đúng role nhưng không sở hữu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | GET /pm/projects/{id} | dự án của PM khác → 403")
    void tc008_chiTietDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(get(EP + "/" + id))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn không phải PM sở hữu dự án này"));
    }

    /** TC-009 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | GET /pm/projects/9999 | không tồn tại → 404")
    void tc009_chiTietKhongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy dự án"));
    }

    // ── tạo dự án ───────────────────────────────────────────────────────

    /**
     * TC-010 — Happy path: PM tạo dự án. Kiểm cả hai giá trị hệ thống tự điền
     * mà form không gửi: chủ sở hữu = người đang đăng nhập, mã dự án tự sinh.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-010 | POST /pm/projects | hợp lệ → 201 + owner là chính PM + mã tự sinh")
    void tc010_taoDuAn() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"Du An Moi\",\"createAzureProject\":false}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.projectName").value("Du An Moi"))
           .andExpect(jsonPath("$.ownerPmId").value(3))
           .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(projectRepo.count()).isEqualTo(2);
        Project moi = projectRepo.findAll().stream()
                .filter(p -> "Du An Moi".equals(p.getProjectName())).findFirst().orElseThrow();
        assertThat(moi.getProjectCode()).as("mã dự án phải được sinh tự động").startsWith("PRJ-");
    }

    /** TC-011 — Input Validation. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-011 | POST /pm/projects | tên dự án rỗng → 400")
    void tc011_thieuTen() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.projectName").value("Tên dự án là bắt buộc"));
    }

    /** TC-012 — Lỗi nghiệp vụ: trạng thái ngoài danh sách cho phép. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-012 | POST /pm/projects | status=DONE → 400")
    void tc012_trangThaiKhongHopLe() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"Du An Moi\",\"status\":\"DONE\",\"createAzureProject\":false}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Trạng thái dự án không hợp lệ (ACTIVE/FULFILLED/CANCELLED)"));
    }

    /** TC-013 — Lỗi nghiệp vụ: lịch dự án ngược. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-013 | POST /pm/projects | endDate < startDate → 400")
    void tc013_lichNguoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"projectName":"Du An Moi","startDate":"2026-06-01",
                                  "endDate":"2026-01-01","createAzureProject":false}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Ngày kết thúc dự án phải lớn hơn hoặc bằng ngày bắt đầu"));
    }

    /** TC-014 — Boundary: start = end phải được chấp nhận (dự án 1 ngày). */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-014 | POST /pm/projects | startDate = endDate → 201")
    void tc014_duAnMotNgay() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"projectName":"Du An Mot Ngay","startDate":"2026-06-01",
                                  "endDate":"2026-06-01","createAzureProject":false}
                                 """))
           .andExpect(status().isCreated());
    }

    /** TC-015 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-015 | POST /pm/projects | Director → 403 (read-only)")
    void tc015_directorKhongTaoDuoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"Du An Moi\"}"))
           .andExpect(status().isForbidden());
    }

    // ── cập nhật ────────────────────────────────────────────────────────

    /** TC-016 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-016 | PUT /pm/projects/1 | đổi tên + trạng thái → 200 + DB đổi")
    void tc016_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"Alpha Da Sua\",\"status\":\"FULFILLED\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("FULFILLED"));

        assertThat(projectRepo.findById(1L).orElseThrow().getProjectName())
                .isEqualTo("Alpha Da Sua");
    }

    /**
     * TC-017 — Cập nhật một phần: chỉ gửi endDate, nhưng vẫn phải đối chiếu với
     * startDate ĐANG LƯU trong DB chứ không bỏ qua kiểm tra.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-017 | PUT /pm/projects/{id} | chỉ gửi endDate sớm hơn startDate đã lưu → 400")
    void tc017_capNhatMotPhanVanKiemTraNgay() throws Exception {
        Long id = duAnCuaToiCoLich();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endDate\":\"2025-01-01\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Ngày kết thúc dự án phải lớn hơn hoặc bằng ngày bắt đầu"));
    }

    /** TC-018 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-018 | PUT /pm/projects/{id} | dự án của PM khác → 403 + DB không đổi")
    void tc018_suaDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"Bi Chiem\"}"))
           .andExpect(status().isForbidden());

        assertThat(projectRepo.findById(id).orElseThrow().getProjectName())
                .isEqualTo("Du An Cua Nguoi Khac");
    }

    /** TC-019 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | PUT /pm/projects/9999 | không tồn tại → 404")
    void tc019_suaKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectName\":\"X\"}"))
           .andExpect(status().isNotFound());
    }

    // ── xoá mềm ─────────────────────────────────────────────────────────

    /** TC-020 — Happy path: xoá mềm theo Soft Deletion Policy. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-020 | DELETE /pm/projects/1 | → 204 + xoá MỀM (bản ghi còn, deleted=true)")
    void tc020_xoaMem() throws Exception {
        mvc.perform(delete(EP + "/1")).andExpect(status().isNoContent());

        assertThat(projectRepo.count()).as("xoá mềm thì bản ghi phải còn").isEqualTo(1);
        assertThat(projectRepo.findById(1L).orElseThrow().isDeleted()).isTrue();
    }

    /** TC-021 — Sau khi xoá mềm thì mọi đường đọc đều coi như không tồn tại. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-021 | DELETE rồi GET lại | → 404 + biến khỏi danh sách")
    void tc021_daXoaThiKhongDocDuoc() throws Exception {
        mvc.perform(delete(EP + "/1")).andExpect(status().isNoContent());

        mvc.perform(get(EP + "/1")).andExpect(status().isNotFound());
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-022 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-022 | DELETE /pm/projects/{id} | dự án của PM khác → 403 + không bị xoá")
    void tc022_xoaDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(delete(EP + "/" + id)).andExpect(status().isForbidden());

        assertThat(projectRepo.findById(id).orElseThrow().isDeleted()).isFalse();
    }

    /** TC-023 — NFR-SEC01. */
    @Test
    @DisplayName("TC-023 | DELETE /pm/projects/1 | không có phiên → 401")
    void tc023_xoaChuaDangNhap() throws Exception {
        mvc.perform(delete(EP + "/1")).andExpect(status().isUnauthorized());
    }
}
