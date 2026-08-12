package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import com.g105.prms_backend.repository.JobLevelRepository;

/**
 * L2 — sheet TC_JobLevelController (SCR-18/19/20 Job level List / Create / Update).
 *
 * <p>Seed có 2 bậc: JUNIOR (id=1), SENIOR (id=2).</p>
 *
 * <p>Lưu ý phân quyền không đối xứng: GET mở cho 6 vai trò nhưng CỐ Ý loại
 * DIRECTOR, còn tạo/sửa/xoá chỉ ADMIN. Vì vậy test "sai role" của GET dùng
 * director_01, còn của CUD dùng hr_01.</p>
 *
 * <p>DELETE là xoá mềm: service chỉ đặt active=false chứ không xoá bản ghi.</p>
 */
class JobLevelControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/dictionaries/job-levels";

    @Autowired
    private JobLevelRepository repo;

    private String body(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }

    // ── GET ─────────────────────────────────────────────────────────────

    /** TC-001 — Happy path: mọi vai trò được phép đều đọc được từ điển. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /job-levels | Staff → 200 + 2 bậc trong seed")
    void tc001_docDanhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-002 — Security: DIRECTOR không nằm trong danh sách được phép đọc. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /job-levels | DIRECTOR không được phép → 403")
    void tc002_directorKhongDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /job-levels | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── POST ────────────────────────────────────────────────────────────

    /** TC-004 — Happy path: Admin thêm bậc mới, DB tăng thêm 1 bản ghi. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | POST /job-levels | Admin tạo mới → 201 + DB có 3 bậc")
    void tc004_taoMoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("EXPERT", "Expert")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("EXPERT"));

        assertThat(repo.count()).isEqualTo(3);
    }

    /** TC-005 — Input Validation: thiếu code. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | POST /job-levels | code rỗng → 400")
    void tc005_thieuCode() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "Expert")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.code").value("Code is required"));
    }

    /** TC-006 — Input Validation: thiếu name. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | POST /job-levels | name rỗng → 400")
    void tc006_thieuName() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("EXPERT", "")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.name").value("Name is required"));
    }

    /** TC-007 — Lỗi nghiệp vụ: mã trùng bản ghi đã có trong seed. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-007 | POST /job-levels | code trùng JUNIOR → 409")
    void tc007_codeTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("JUNIOR", "Junior lan 2")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Code already exists: JUNIOR"));

        assertThat(repo.count()).isEqualTo(2);
    }

    /** TC-008 — Security: chỉ Admin được tạo. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-008 | POST /job-levels | sai role (HR) → 403")
    void tc008_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("EXPERT", "Expert")))
           .andExpect(status().isForbidden());
    }

    // ── PUT ─────────────────────────────────────────────────────────────

    /** TC-009 — Happy path: đổi tên bậc JUNIOR. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-009 | PUT /job-levels/1 | đổi tên → 200 + DB đổi theo")
    void tc009_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("JUNIOR", "Junior Developer")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.name").value("Junior Developer"));

        assertThat(repo.findById(1).orElseThrow().getName()).isEqualTo("Junior Developer");
    }

    /** TC-010 — Lỗi nghiệp vụ: id không tồn tại. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PUT /job-levels/9999 | không tồn tại → 404")
    void tc010_khongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("X", "X")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("JobLevel not found"));
    }

    /** TC-011 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-011 | PUT /job-levels/1 | sai role (HR) → 403")
    void tc011_saiRoleSua() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("JUNIOR", "X")))
           .andExpect(status().isForbidden());
    }

    // ── DELETE (xoá mềm) ────────────────────────────────────────────────

    /** TC-012 — Happy path: xoá mềm, bản ghi vẫn còn nhưng active=false. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-012 | DELETE /job-levels/2 | → 204 + xoá MỀM (active=false)")
    void tc012_xoaMem() throws Exception {
        mvc.perform(delete(EP + "/2"))
           .andExpect(status().isNoContent());

        assertThat(repo.count()).as("xoá mềm thì bản ghi phải còn").isEqualTo(2);
        assertThat(repo.findById(2).orElseThrow().isActive()).isFalse();
    }

    /** TC-013 — Lỗi nghiệp vụ: xoá id không tồn tại. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-013 | DELETE /job-levels/9999 | không tồn tại → 404")
    void tc013_xoaKhongTonTai() throws Exception {
        mvc.perform(delete(EP + "/9999"))
           .andExpect(status().isNotFound());
    }

    /** TC-014 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-014 | DELETE /job-levels/1 | sai role (HR) → 403")
    void tc014_saiRoleXoa() throws Exception {
        mvc.perform(delete(EP + "/1")).andExpect(status().isForbidden());
    }
}
