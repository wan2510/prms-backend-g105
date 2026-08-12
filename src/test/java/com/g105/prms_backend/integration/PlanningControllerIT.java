package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.g105.prms_backend.repository.MilestoneRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectScopeRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_PlanningController (SCR-29, UC-21 Milestone + UC-22 Scope).
 *
 * <p>Dự án seed (id=1) do pm_01 sở hữu và KHÔNG có start/end date, nên luật
 * "milestone phải nằm trong lịch dự án" không kích hoạt ở các ca thường. Ca
 * kiểm luật đó ({@link #tc012_ngoaiLichDuAn()}) tự dựng một dự án có lịch.</p>
 *
 * <p>Đối chiếu thú vị với TC_ProjectController: ở đây Director ĐỌC ĐƯỢC planning
 * của mọi dự án ({@code @PreAuthorize} có DIRECTOR trên cả hai endpoint GET),
 * trong khi ở ProjectController Director lại không mở được chi tiết dự án.</p>
 *
 * <p>UC-21 BR-02: KHÔNG có endpoint xoá milestone — huỷ bằng cách đặt
 * status = CANCELLED qua PUT (TC-018).</p>
 */
class PlanningControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/pm/planning";

    @Autowired
    private MilestoneRepository milestoneRepo;

    @Autowired
    private ProjectScopeRepository scopeRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String milestone(long projectId, String name, String start, String end) {
        return """
               {"projectId":%d,"name":"%s","startDate":"%s","endDate":"%s",
                "description":"Mo ta milestone"}
               """.formatted(projectId, name, start, end);
    }

    private String scopeItem(long projectId, String moTa, Boolean inScope) {
        return """
               {"projectId":%d,"description":"%s","inScope":%s,"notes":"Ghi chu"}
               """.formatted(projectId, moTa, inScope);
    }

    /** Dự án do rm_01 (staff_id=4) sở hữu. */
    private Long duAnCuaNguoiKhac() {
        return projectRepo.save(Project.builder()
                .projectName("Du An Cua Nguoi Khac")
                .ownerPm(staffRepo.findById(4).orElseThrow())
                .status("ACTIVE").deleted(false).build()).getProjectId();
    }

    /** Tạo sẵn 1 milestone của dự án 1 và trả về id. */
    private Long taoMilestone() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(1, "Giai doan 1", "2026-03-01", "2026-04-30")))
           .andExpect(status().isCreated());
        return milestoneRepo.findByProject_ProjectIdAndDeletedFalseOrderByStartDateAsc(1L)
                .get(0).getMilestoneId();
    }

    // ══ UC-21: MILESTONE ═══════════════════════════════════════════════

    /** TC-001 — Happy path: dự án chưa có milestone nào. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /planning/milestones?projectId=1 | PM → 200 + []")
    void tc001_danhSachMilestone() throws Exception {
        mvc.perform(get(EP + "/milestones").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — SCR-29: Director đọc được planning của dự án bất kỳ (read-only). */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /planning/milestones | Director đọc dự án không phải của mình → 200")
    void tc002_directorDocDuoc() throws Exception {
        mvc.perform(get(EP + "/milestones").param("projectId", "1"))
           .andExpect(status().isOk());
    }

    /** TC-003 — Thiếu tham số bắt buộc (nhóm lỗi 500→400 đã sửa). */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | GET /planning/milestones | thiếu projectId → 400")
    void tc003_thieuProjectId() throws Exception {
        mvc.perform(get(EP + "/milestones")).andExpect(status().isBadRequest());
    }

    /** TC-004 — Phạm vi dữ liệu: PM đọc planning dự án của PM khác. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /planning/milestones | dự án của PM khác → 403")
    void tc004_duAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(get(EP + "/milestones").param("projectId", String.valueOf(id)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn không phải PM của dự án này"));
    }

    /** TC-005 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | GET /planning/milestones?projectId=9999 | → 404")
    void tc005_duAnKhongTonTai() throws Exception {
        mvc.perform(get(EP + "/milestones").param("projectId", "9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy dự án"));
    }

    /** TC-006 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-006 | GET /planning/milestones | sai role (TL) → 403")
    void tc006_saiRoleDoc() throws Exception {
        mvc.perform(get(EP + "/milestones").param("projectId", "1"))
           .andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /planning/milestones | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/milestones").param("projectId", "1"))
           .andExpect(status().isUnauthorized());
    }

    /** TC-008 — Happy path: milestone mới luôn bắt đầu ở trạng thái PENDING. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | POST /planning/milestones | hợp lệ → 201 + status PENDING")
    void tc008_taoMilestone() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(1, "Giai doan 1", "2026-03-01", "2026-04-30")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.name").value("Giai doan 1"))
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.projectName").value("Test Project Alpha"));

        assertThat(milestoneRepo.count()).isEqualTo(1);
    }

    /** TC-009 — Input Validation. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | POST /planning/milestones | tên rỗng → 400")
    void tc009_thieuTen() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(1, "", "2026-03-01", "2026-04-30")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.name").value("Tên milestone là bắt buộc"));
    }

    /** TC-010 — Input Validation: thiếu ngày. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-010 | POST /planning/milestones | thiếu startDate → 400")
    void tc010_thieuNgay() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":1,\"name\":\"Giai doan 1\",\"endDate\":\"2026-04-30\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.startDate").value("Start date là bắt buộc"));
    }

    /** TC-011 — Lỗi nghiệp vụ: ngày ngược. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-011 | POST /planning/milestones | endDate < startDate → 400")
    void tc011_ngayNguoc() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(1, "Giai doan 1", "2026-04-30", "2026-03-01")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Ngày kết thúc milestone phải lớn hơn hoặc bằng ngày bắt đầu"));
    }

    /**
     * TC-012 — UC-21 BR-01: milestone phải nằm trong lịch dự án. Luật này chỉ
     * kích hoạt khi dự án CÓ start/end date, nên test tự dựng dự án có lịch —
     * dự án seed để trống ngày nên không kiểm được.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-012 | POST /planning/milestones | milestone vượt lịch dự án → 400 (BR-01)")
    void tc012_ngoaiLichDuAn() throws Exception {
        Long id = projectRepo.save(Project.builder()
                .projectName("Du An Co Lich")
                .ownerPm(staffRepo.findById(3).orElseThrow())
                .status("ACTIVE")
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 6, 30))
                .deleted(false).build()).getProjectId();

        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(id, "Vuot lich", "2026-06-01", "2026-12-31")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Thời gian milestone phải nằm trong lịch dự án"));
    }

    /** TC-013 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-013 | POST /planning/milestones | vào dự án của PM khác → 403")
    void tc013_taoVaoDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(id, "Giai doan 1", "2026-03-01", "2026-04-30")))
           .andExpect(status().isForbidden());
    }

    /** TC-014 — Security: Director đọc được nhưng KHÔNG ghi được. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-014 | POST /planning/milestones | Director → 403 (read-only)")
    void tc014_directorKhongGhiDuoc() throws Exception {
        mvc.perform(post(EP + "/milestones").contentType(MediaType.APPLICATION_JSON)
                        .content(milestone(1, "Giai doan 1", "2026-03-01", "2026-04-30")))
           .andExpect(status().isForbidden());
    }

    /** TC-015 — Happy path: cập nhật tên + tiến độ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-015 | PUT /planning/milestones/{id} | → 200 + DB đổi tên & status")
    void tc015_capNhatMilestone() throws Exception {
        Long id = taoMilestone();

        mvc.perform(put(EP + "/milestones/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"name":"Giai doan 1 - da sua","startDate":"2026-03-01",
                                  "endDate":"2026-05-31","status":"IN_PROGRESS"}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        assertThat(milestoneRepo.findById(id).orElseThrow().getName())
                .isEqualTo("Giai doan 1 - da sua");
    }

    /** TC-016 — Lỗi nghiệp vụ: trạng thái ngoài danh sách cho phép. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-016 | PUT /planning/milestones/{id} | status=DONE → 400")
    void tc016_statusKhongHopLe() throws Exception {
        Long id = taoMilestone();

        mvc.perform(put(EP + "/milestones/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"name":"Giai doan 1","startDate":"2026-03-01",
                                  "endDate":"2026-04-30","status":"DONE"}
                                 """))
           .andExpect(status().isBadRequest());
    }

    /** TC-017 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-017 | PUT /planning/milestones/9999 | không tồn tại → 404")
    void tc017_milestoneKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/milestones/9999").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"name":"X","startDate":"2026-03-01","endDate":"2026-04-30"}
                                 """))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy milestone"));
    }

    /**
     * TC-018 — UC-21 BR-02: milestone không được xoá. Cách huỷ duy nhất là đặt
     * status = CANCELLED, và bản ghi vẫn phải nằm nguyên trong danh sách.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-018 | PUT status=CANCELLED | → 200 + milestone VẪN CÒN trong danh sách (BR-02)")
    void tc018_huyBangCancelled() throws Exception {
        Long id = taoMilestone();

        mvc.perform(put(EP + "/milestones/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"name":"Giai doan 1","startDate":"2026-03-01",
                                  "endDate":"2026-04-30","status":"CANCELLED"}
                                 """))
           .andExpect(status().isOk());

        mvc.perform(get(EP + "/milestones").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].status").value("CANCELLED"));
    }

    // ══ UC-22: SCOPE ═══════════════════════════════════════════════════

    /** TC-019 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | GET /planning/scope-items?projectId=1 | → 200 + []")
    void tc019_danhSachScope() throws Exception {
        mvc.perform(get(EP + "/scope-items").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-020 — Happy path: hạng mục In-Scope. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-020 | POST /planning/scope-items | inScope=true → 201")
    void tc020_taoScopeTrongPhamVi() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "Xay dung module bao cao", true)))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.inScope").value(true))
           .andExpect(jsonPath("$.description").value("Xay dung module bao cao"));

        assertThat(scopeRepo.count()).isEqualTo(1);
    }

    /** TC-021 — Happy path: hạng mục Out-of-Scope cũng phải lưu được. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-021 | POST /planning/scope-items | inScope=false → 201 + lưu đúng Out-of-Scope")
    void tc021_taoScopeNgoaiPhamVi() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "Tich hop he thong ngoai", false)))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.inScope").value(false));

        assertThat(scopeRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtAsc(1L)
                .get(0).isInScope()).isFalse();
    }

    /**
     * TC-022 — UC-22 BR-01: phải chọn In-Scope hay Out-of-Scope, không được bỏ
     * trống. Đây là lý do {@code inScope} khai kiểu Boolean (bọc) chứ không phải
     * boolean nguyên thuỷ — nếu dùng boolean thì null sẽ lặng lẽ thành false.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-022 | POST /planning/scope-items | thiếu inScope → 400 (BR-01)")
    void tc022_thieuInScope() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "Khong ro pham vi", null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.inScope")
                   .value("Phải chọn In-Scope hoặc Out-of-Scope"));
    }

    /** TC-023 — Input Validation. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-023 | POST /planning/scope-items | mô tả rỗng → 400")
    void tc023_thieuMoTa() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "", true)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.description").value("Mô tả scope là bắt buộc"));
    }

    /** TC-024 — Happy path: đổi hạng mục từ In-Scope sang Out-of-Scope. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-024 | PUT /planning/scope-items/{id} | In → Out-of-Scope → 200 + DB đổi")
    void tc024_capNhatScope() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "Xay dung module bao cao", true)))
           .andExpect(status().isCreated());
        Long id = scopeRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtAsc(1L)
                .get(0).getScopeId();

        mvc.perform(put(EP + "/scope-items/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"description":"Xay dung module bao cao","inScope":false,
                                  "notes":"Chuyen sang pha 2"}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.inScope").value(false));

        assertThat(scopeRepo.findById(id).orElseThrow().isInScope()).isFalse();
    }

    /** TC-025 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-025 | PUT /planning/scope-items/9999 | không tồn tại → 404")
    void tc025_scopeKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/scope-items/9999").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"X\",\"inScope\":true}"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy scope item"));
    }

    /** TC-026 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-026 | POST /planning/scope-items | vào dự án của PM khác → 403")
    void tc026_scopeDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(id, "Hang muc lac", true)))
           .andExpect(status().isForbidden());
    }

    /** TC-027 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-027 | POST /planning/scope-items | Director → 403 (read-only)")
    void tc027_directorKhongGhiScope() throws Exception {
        mvc.perform(post(EP + "/scope-items").contentType(MediaType.APPLICATION_JSON)
                        .content(scopeItem(1, "Hang muc", true)))
           .andExpect(status().isForbidden());
    }

    /** TC-028 — NFR-SEC01. */
    @Test
    @DisplayName("TC-028 | GET /planning/scope-items | không có phiên → 401")
    void tc028_scopeChuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/scope-items").param("projectId", "1"))
           .andExpect(status().isUnauthorized());
    }
}
