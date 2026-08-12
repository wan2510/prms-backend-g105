package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * L2 — sheet TC_AuthController (workbook Report_5_2_IntegrationTests_L2).
 *
 * <p>Mỗi method ứng 1-1 với một Test Case ID trong workbook. Khi test fail, tra
 * mã trong Javadoc để cập nhật cột Status / Defect ID của đúng dòng.</p>
 *
 * <p>Đây là controller đầu tiên được test vì đăng nhập là cửa vào hệ thống: mọi
 * test case của 36 controller còn lại đều giả định luồng này chạy đúng.</p>
 */
class AuthControllerIT extends BaseIntegrationTest {

    private static final String LOGIN = "/api/auth/login";

    @Autowired
    private UserAccountRepository accountRepo;

    private String body(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    // ── UC-44 Log In ────────────────────────────────────────────────────

    /** TC-INT-AuthController-003 — UC-44 — Happy path. */
    @Test
    @DisplayName("TC-003 | POST /api/auth/login | đăng nhập đúng → 200 + token + role")
    void tc003_dangNhapThanhCong() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("staff_01", "123456")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.token").isNotEmpty())
           .andExpect(jsonPath("$.role").value("STAFF"))
           .andExpect(jsonPath("$.fullName").value("Test Staff 01"));
    }

    /**
     * TC-INT-AuthController-004 — UC-44 — endpoint không khai @PreAuthorize.
     *
     * <p>Với login thì đây là ĐÚNG chứ không phải lỗ hổng: chưa đăng nhập thì
     * lấy đâu ra quyền. Test khẳng định endpoint mở cho người chưa có phiên.</p>
     */
    @Test
    @DisplayName("TC-004 | POST /api/auth/login | gọi được khi CHƯA đăng nhập")
    void tc004_loginKhongCanPhien() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("staff_01", "123456")))
           .andExpect(status().isOk());
    }

    /** TC-INT-AuthController-005 — Input Validation — @NotBlank username (hướng server-side). */
    @Test
    @DisplayName("TC-005 | POST /api/auth/login | username rỗng → 400")
    void tc005_usernameRong() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "123456")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.username").value("Username không được để trống"));
    }

    /** TC-INT-AuthController-006 — Input Validation — @NotBlank password (hướng server-side). */
    @Test
    @DisplayName("TC-006 | POST /api/auth/login | password rỗng → 400")
    void tc006_passwordRong() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("staff_01", "")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.password").value("Password không được để trống"));
    }

    /** TC-INT-AuthController-007 — Functional — sai mật khẩu → 401. */
    @Test
    @DisplayName("TC-007 | POST /api/auth/login | sai mật khẩu → 401")
    void tc007_saiMatKhau() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("staff_01", "sai-mat-khau")))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.message").value("Tên đăng nhập hoặc mật khẩu không đúng"));
    }

    /** TC-INT-AuthController-008 — Functional — tài khoản không tồn tại → 401. */
    @Test
    @DisplayName("TC-008 | POST /api/auth/login | username không tồn tại → 401")
    void tc008_taiKhoanKhongTonTai() throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(body("khong_ton_tai", "123456")))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.message").value("Tên đăng nhập hoặc mật khẩu không đúng"));
    }

    // ── UC-46 Manage Account — mở khoá ──────────────────────────────────

    /** TC-INT-AuthController-001 — UC-46 — Happy path: Admin mở khoá tài khoản. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | PATCH .../unlock | Admin mở khoá → 200 + DB về ACTIVE")
    void tc001_adminMoKhoaTaiKhoan() throws Exception {
        Account a = accountRepo.findByUsernameAndDeletedFalse("staff_01").orElseThrow();
        a.setStatus("LOCKED");
        a.setFailedLoginCount(5);
        accountRepo.save(a);

        mvc.perform(patch("/api/auth/accounts/" + a.getUserId() + "/unlock"))
           .andExpect(status().is2xxSuccessful());

        Account sau = accountRepo.findById(a.getUserId()).orElseThrow();
        assertThat(sau.getStatus()).isEqualTo("ACTIVE");
        assertThat(sau.getFailedLoginCount()).isZero();
    }

    /** TC-INT-AuthController-002 — Security — DIRECTOR không được mở khoá. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | PATCH .../unlock | sai role (DIRECTOR) → 403")
    void tc002_saiRoleKhongMoKhoaDuoc() throws Exception {
        Account a = accountRepo.findByUsernameAndDeletedFalse("staff_01").orElseThrow();

        mvc.perform(patch("/api/auth/accounts/" + a.getUserId() + "/unlock"))
           .andExpect(status().isForbidden());
    }
}
