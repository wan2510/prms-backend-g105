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

import com.g105.prms_backend.repository.SkillsetRepository;

/**
 * L2 — sheet TC_SkillsetController (SCR-24/25/26 Skill set List / Update / Create).
 *
 * <p>Seed có 2 kỹ năng: JAVA (id=1), REACT (id=2).</p>
 *
 * <p>Từ điển này quan trọng hơn hai cái kia: {@code SkillRequestService.decide()}
 * từ chối duyệt khi kỹ năng chưa bật active, nên việc toggle ở đây ảnh hưởng
 * trực tiếp tới luồng cập nhật kỹ năng của nhân sự.</p>
 */
class SkillsetControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/dictionaries/skillsets";

    @Autowired
    private SkillsetRepository repo;

    private String body(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-001 | GET /skillsets | TL → 200 + 2 kỹ năng trong seed")
    void tc001_docDanhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-002 — Security: DIRECTOR không thuộc danh sách được đọc. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /skillsets | DIRECTOR → 403")
    void tc002_directorKhongDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /skillsets | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-004 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | POST /skillsets | Admin tạo → 201 + DB có 3")
    void tc004_taoMoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("SPRING", "Spring Boot")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("SPRING"));

        assertThat(repo.count()).isEqualTo(3);
    }

    /** TC-005 — Input Validation. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | POST /skillsets | name rỗng → 400")
    void tc005_thieuName() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("SPRING", "")))
           .andExpect(status().isBadRequest());
    }

    /** TC-006 — Lỗi nghiệp vụ: mã trùng. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | POST /skillsets | code trùng JAVA → 409")
    void tc006_codeTrung() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("JAVA", "Java lan 2")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Code already exists: JAVA"));
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-007 | POST /skillsets | sai role (HR) → 403")
    void tc007_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("SPRING", "Spring")))
           .andExpect(status().isForbidden());
    }

    /** TC-008 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PUT /skillsets/1 | đổi tên → 200 + DB đổi")
    void tc008_capNhat() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("JAVA", "Java Core")))
           .andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().getName()).isEqualTo("Java Core");
    }

    /** TC-009 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-009 | PUT /skillsets/9999 | không tồn tại → 404")
    void tc009_khongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("X", "X")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Skillset not found"));
    }

    /** TC-010 — Happy path: toggle. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PATCH /skillsets/1/toggle | → 200 + active đảo")
    void tc010_toggle() throws Exception {
        boolean truoc = repo.findById(1).orElseThrow().isActive();

        mvc.perform(patch(EP + "/1/toggle")).andExpect(status().isOk());

        assertThat(repo.findById(1).orElseThrow().isActive()).isNotEqualTo(truoc);
    }

    /** TC-011 — Security. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | PATCH /skillsets/1/toggle | sai role (STAFF) → 403")
    void tc011_saiRoleToggle() throws Exception {
        mvc.perform(patch(EP + "/1/toggle")).andExpect(status().isForbidden());
    }
}
