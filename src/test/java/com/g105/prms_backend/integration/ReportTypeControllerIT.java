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

import com.g105.prms_backend.model.entity.ReportType;
import com.g105.prms_backend.repository.ReportTypeRepository;

/**
 * L2 — sheet TC_ReportTypeController (UC-43 Create Report Type; lưu ý UC-43 trong
 * UCS bị đặt nhầm tiêu đề "Create Conflict" — xem CLAUDE.md Part D).
 *
 * <p>Quyền giống ProjectType: {@code @PreAuthorize("hasRole('ADMIN')")} ở cấp class.</p>
 *
 * <p>Điểm khác biệt duy nhất so với 4 từ điển kia: seed KHÔNG có bản ghi report_type
 * nào. Vì vậy TC-001 kỳ vọng danh sách rỗng, còn các test sửa/toggle phải tự tạo
 * dữ liệu qua repository trước khi gọi API.</p>
 */
class ReportTypeControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/admin/report-types";

    @Autowired
    private ReportTypeRepository repo;

    private String body(String code, String name) {
        return "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}";
    }

    /** Tạo sẵn 1 loại báo cáo trong DB và trả về id. */
    private Integer seedOne(String code, String name) {
        ReportType e = new ReportType();
        e.setCode(code);
        e.setName(name);
        e.setActive(true);
        return repo.save(e).getReportTypeId();
    }

    /** TC-001 — Happy path: seed rỗng nên danh sách rỗng. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | GET /report-types | Admin → 200 + danh sách rỗng")
    void tc001_docDanhSachRong() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-002 | GET /report-types | sai role (RM) → 403")
    void tc002_saiRoleDoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /report-types | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /** TC-004 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | POST /report-types | Admin tạo → 201 + DB có 1")
    void tc004_taoMoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", "Weekly Report")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("WEEKLY"));

        assertThat(repo.count()).isEqualTo(1);
    }

    /** TC-005 — Input Validation. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | POST /report-types | code rỗng → 400")
    void tc005_thieuCode() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "Weekly Report")))
           .andExpect(status().isBadRequest());
    }

    /** TC-006 — Lỗi nghiệp vụ: mã trùng bản ghi vừa tự tạo. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | POST /report-types | code trùng → 409")
    void tc006_codeTrung() throws Exception {
        seedOne("WEEKLY", "Weekly Report");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", "Weekly lan 2")))
           .andExpect(status().isConflict());
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-007 | POST /report-types | sai role (HR) → 403")
    void tc007_saiRoleTao() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", "Weekly")))
           .andExpect(status().isForbidden());
    }

    /** TC-008 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PUT /report-types/{id} | đổi tên → 200 + DB đổi")
    void tc008_capNhat() throws Exception {
        Integer id = seedOne("WEEKLY", "Weekly Report");

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(body("WEEKLY", "Weekly Status Report")))
           .andExpect(status().isOk());

        assertThat(repo.findById(id).orElseThrow().getName())
                .isEqualTo("Weekly Status Report");
    }

    /** TC-009 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-009 | PUT /report-types/9999 | không tồn tại → 404")
    void tc009_khongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("X", "X")))
           .andExpect(status().isNotFound());
    }

    /** TC-010 — Happy path: toggle. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PATCH /report-types/{id}/toggle | → 200 + active=false")
    void tc010_toggle() throws Exception {
        Integer id = seedOne("WEEKLY", "Weekly Report");

        mvc.perform(patch(EP + "/" + id + "/toggle")).andExpect(status().isOk());

        assertThat(repo.findById(id).orElseThrow().isActive()).isFalse();
    }
}
