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

import com.g105.prms_backend.repository.JobPositionRepository;

/**
 * L2 — sheet TC_JobPositionController (SCR-21/22/23 Job position List / Create / Update).
 *
 * <p>Seed có 1 vị trí: DEV (id=1). Khác JobLevel ở chỗ dùng PATCH toggle thay
 * cho DELETE — nhưng bản chất vẫn là bật/tắt cờ active.</p>
 */
class JobPositionControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/dictionaries/job-positions";

    @Autowired
    private JobPositionRepository repo;

    private String body(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-001 | GET /job-positions | HR → 200 + 1 vị trí trong seed")
    void tc001_docDanhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-002 — Security: DIRECTOR không thuộc danh sách được đọc. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /job-positions | DIRECTOR → 403")
    void tc002_directorKhongDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /job-positions | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-004 — Happy path: tạo mới. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | POST /job-positions | Admin tạo → 201 + DB có 2")
    void tc004_taoMoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("BA", "Business Analyst")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("BA"));

        assertThat(repo.count()).isEqualTo(2);
    }

    /** TC-005 — Input Validation. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | POST /job-positions | code rỗng → 400")
    void tc005_thieuCode() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "Business Analyst")))
           .andExpect(status().isBadRequest());
    }

    /** TC-006 — Lỗi nghiệp vụ: mã trùng. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | POST /job-positions | code trùng DEV → 409")
    void tc006_codeTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("DEV", "Developer 2")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Code already exists: DEV"));
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-007 | POST /job-positions | sai role (HR) → 403")
    void tc007_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("BA", "BA")))
           .andExpect(status().isForbidden());
    }

    /** TC-008 — Happy path: cập nhật. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PUT /job-positions/1 | đổi tên → 200 + DB đổi")
    void tc008_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("DEV", "Software Developer")))
           .andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().getName()).isEqualTo("Software Developer");
    }

    /** TC-009 — Lỗi nghiệp vụ: không tồn tại. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-009 | PUT /job-positions/9999 | không tồn tại → 404")
    void tc009_khongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("X", "X")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("JobPosition not found"));
    }

    /** TC-010 — Happy path: toggle tắt cờ active. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PATCH /job-positions/1/toggle | → 200 + active đảo")
    void tc010_toggle() throws Exception {
        boolean truoc = repo.findById(1).orElseThrow().isActive();

        mvc.perform(patch(EP + "/1/toggle")).andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().isActive()).isNotEqualTo(truoc);
    }

    /** TC-011 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-011 | PATCH /job-positions/1/toggle | sai role (HR) → 403")
    void tc011_saiRoleToggle() throws Exception {
        mvc.perform(patch(EP + "/1/toggle")).andExpect(status().isForbidden());
    }
}
