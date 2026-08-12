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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * L2 — sheet TC_ProfileController (SCR-02 My Profile, SCR-04 Change Password).
 *
 * <p>Controller này KHÔNG khai {@code @PreAuthorize} — mọi vai trò đã đăng nhập
 * đều thao tác được, nhưng chỉ trên hồ sơ của CHÍNH MÌNH: tài khoản bị tác động
 * lấy từ phiên đăng nhập chứ không nhận qua body. Vì thế nhóm test ở đây không
 * có ca "sai role" mà thay bằng ca "chưa đăng nhập".</p>
 *
 * <p>Mật khẩu của mọi tài khoản trong seed là {@code 123456} (xem seed-test.sql).</p>
 */
class ProfileControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/profile";

    @Autowired
    private UserAccountRepository accountRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String doiMatKhau(String cu, String moi) {
        return "{\"currentPassword\":\"" + cu + "\",\"newPassword\":\"" + moi + "\"}";
    }

    private String doiEmail(String email) {
        return "{\"email\":\"" + email + "\"}";
    }

    // ── GET /me ─────────────────────────────────────────────────────────

    /** TC-001 — Happy path: hồ sơ ghép từ 2 bảng staff + account. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /profile/me | Staff → 200 + hồ sơ của chính mình")
    void tc001_hoSoCuaToi() throws Exception {
        mvc.perform(get(EP + "/me"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.fullName").value("Test Staff 01"))
           .andExpect(jsonPath("$.username").value("staff_01"))
           .andExpect(jsonPath("$.email").value("staff01@prms.test"))
           .andExpect(jsonPath("$.systemRole").value("STAFF"))
           .andExpect(jsonPath("$.team").value("Backend Team"))
           .andExpect(jsonPath("$.status").value("active"));
    }

    /** TC-002 — Vai trò khác cũng xem được hồ sơ của mình, và ra ĐÚNG người đó. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /profile/me | Director → 200 + đúng hồ sơ Director")
    void tc002_moiRoleDeuCoHoSo() throws Exception {
        mvc.perform(get(EP + "/me"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value("director_01"))
           .andExpect(jsonPath("$.systemRole").value("DIRECTOR"));
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /profile/me | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/me")).andExpect(status().isUnauthorized());
    }

    // ── PUT /me ─────────────────────────────────────────────────────────

    /** TC-004 — Happy path: đổi email liên hệ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-004 | PUT /profile/me | email mới → 200 + DB đổi theo")
    void tc004_doiEmail() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("staff01.moi@prms.test")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.email").value("staff01.moi@prms.test"));

        assertThat(accountRepo.findByUsernameAndDeletedFalse("staff_01").orElseThrow().getEmail())
                .isEqualTo("staff01.moi@prms.test");
    }

    /**
     * TC-005 — Edge case: gửi lại chính email đang dùng. Phải đi lọt, vì kiểm tra
     * trùng cố ý bỏ qua tài khoản của chính mình — nếu không, người dùng chỉ sửa
     * một trường khác trên form cũng bị chặn.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-005 | PUT /profile/me | giữ nguyên email của chính mình → 200")
    void tc005_giuNguyenEmail() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("staff01@prms.test")))
           .andExpect(status().isOk());
    }

    /** TC-006 — Lỗi nghiệp vụ: email đang thuộc tài khoản khác. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-006 | PUT /profile/me | email của staff_02 → 409")
    void tc006_emailNguoiKhac() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("staff02@prms.test")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Email đã được sử dụng bởi tài khoản khác."));
    }

    /** TC-007 — Input Validation. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-007 | PUT /profile/me | email sai định dạng → 400")
    void tc007_emailSaiDinhDang() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("khong-phai-email")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.email").value("Email không hợp lệ"));
    }

    /** TC-008 — Input Validation: email rỗng. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-008 | PUT /profile/me | email rỗng → 400")
    void tc008_emailRong() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("")))
           .andExpect(status().isBadRequest());
    }

    /** TC-009 — NFR-SEC01. */
    @Test
    @DisplayName("TC-009 | PUT /profile/me | không có phiên → 401")
    void tc009_doiEmailChuaDangNhap() throws Exception {
        mvc.perform(put(EP + "/me").contentType(MediaType.APPLICATION_JSON)
                        .content(doiEmail("x@prms.test")))
           .andExpect(status().isUnauthorized());
    }

    // ── POST /change-password (SCR-04) ──────────────────────────────────

    /** TC-010 — Happy path: mật khẩu mới thực sự được lưu dạng hash mới. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-010 | POST /profile/change-password | đúng mật khẩu cũ → 200 + hash đổi")
    void tc010_doiMatKhau() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("123456", "matkhaumoi789")))
           .andExpect(status().isOk());

        String hash = accountRepo.findByUsernameAndDeletedFalse("staff_01")
                .orElseThrow().getPasswordHash();
        assertThat(passwordEncoder.matches("matkhaumoi789", hash)).isTrue();
        assertThat(passwordEncoder.matches("123456", hash)).isFalse();
    }

    /** TC-011 — Lỗi nghiệp vụ: xác thực lại chính chủ thất bại. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | POST /profile/change-password | sai mật khẩu hiện tại → 400")
    void tc011_saiMatKhauCu() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("sai-mat-khau", "matkhaumoi789")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Mật khẩu hiện tại không đúng."));
    }

    /** TC-012 — Lỗi nghiệp vụ: đổi sang chính mật khẩu cũ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-012 | POST /profile/change-password | mật khẩu mới trùng mật khẩu cũ → 400")
    void tc012_trungMatKhauCu() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("123456", "123456")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Mật khẩu mới phải khác mật khẩu hiện tại."));
    }

    /** TC-013 — Boundary: mật khẩu mới 5 ký tự, dưới mức tối thiểu 6. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-013 | POST /profile/change-password | mật khẩu mới 5 ký tự → 400")
    void tc013_matKhauQuaNgan() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("123456", "12345")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.newPassword").value("Mật khẩu mới phải có ít nhất 6 ký tự"));
    }

    /** TC-014 — Boundary: đúng 6 ký tự thì phải đi lọt. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | POST /profile/change-password | mật khẩu mới đúng 6 ký tự → 200")
    void tc014_matKhauDuDoDai() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("123456", "abc123")))
           .andExpect(status().isOk());
    }

    /** TC-015 — Input Validation: thiếu mật khẩu hiện tại. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-015 | POST /profile/change-password | thiếu currentPassword → 400")
    void tc015_thieuMatKhauHienTai() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("", "matkhaumoi789")))
           .andExpect(status().isBadRequest());
    }

    /** TC-016 — NFR-SEC01. */
    @Test
    @DisplayName("TC-016 | POST /profile/change-password | không có phiên → 401")
    void tc016_doiMatKhauChuaDangNhap() throws Exception {
        mvc.perform(post(EP + "/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(doiMatKhau("123456", "matkhaumoi789")))
           .andExpect(status().isUnauthorized());
    }
}
