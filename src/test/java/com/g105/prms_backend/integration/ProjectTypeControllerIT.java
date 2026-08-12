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

import com.g105.prms_backend.repository.ProjectTypeRepository;

/**
 * L2 — sheet TC_ProjectTypeController (SCR-31/32/33 Project type List / Create / Update).
 *
 * <p>Khác 3 từ điển ở {@code /api/dictionaries/**}: controller này khai
 * {@code @PreAuthorize("hasRole('ADMIN')")} ở CẤP CLASS, nên ngay cả GET cũng
 * chỉ Admin đọc được. Vì vậy test "sai role" của GET dùng pm_01 — người thực tế
 * cần biết loại dự án nhưng lại không được gọi endpoint này.</p>
 *
 * <p>Seed có 1 loại: OUTSOURCE (id=1).</p>
 */
class ProjectTypeControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/admin/project-types";

    @Autowired
    private ProjectTypeRepository repo;

    private String body(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | GET /project-types | Admin → 200 + 1 loại trong seed")
    void tc001_docDanhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-002 — Security: PM cũng không đọc được vì quyền khai ở cấp class. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /project-types | sai role (PM) → 403")
    void tc002_saiRoleDoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /project-types | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-004 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | POST /project-types | Admin tạo → 201 + DB có 2")
    void tc004_taoMoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("INTERNAL", "Internal")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("INTERNAL"));

        assertThat(repo.count()).isEqualTo(2);
    }

    /** TC-005 — Input Validation. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | POST /project-types | code rỗng → 400")
    void tc005_thieuCode() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "Internal")))
           .andExpect(status().isBadRequest());
    }

    /** TC-006 — Lỗi nghiệp vụ: mã trùng. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | POST /project-types | code trùng OUTSOURCE → 409")
    void tc006_codeTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("OUTSOURCE", "Outsource 2")))
           .andExpect(status().isConflict());
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-007 | POST /project-types | sai role (DIRECTOR) → 403")
    void tc007_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("INTERNAL", "Internal")))
           .andExpect(status().isForbidden());
    }

    /** TC-008 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PUT /project-types/1 | đổi tên → 200 + DB đổi")
    void tc008_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("OUTSOURCE", "Outsourcing")))
           .andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().getName()).isEqualTo("Outsourcing");
    }

    /** TC-009 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-009 | PUT /project-types/9999 | không tồn tại → 404")
    void tc009_khongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("X", "X")))
           .andExpect(status().isNotFound());
    }

    /** TC-010 — Happy path: toggle. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PATCH /project-types/1/toggle | → 200 + active đảo")
    void tc010_toggle() throws Exception {
        boolean truoc = repo.findById(1).orElseThrow().isActive();

        mvc.perform(patch(EP + "/1/toggle")).andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().isActive()).isNotEqualTo(truoc);
    }
}
