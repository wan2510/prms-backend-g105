package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
 * L2 — sheet TC_AccountController (SCR-06 Account List, SCR-07 Edit Account).
 *
 * <p>Toàn bộ endpoint của controller này khai {@code @PreAuthorize("hasRole('ADMIN')")}
 * ở cấp class, nên mọi test "sai role" đều kỳ vọng 403.</p>
 *
 * <p>Nhóm TC-012 trở đi KHÔNG có trong workbook: bộ sinh tài liệu map
 * AccountController -> AccountService theo quy ước tên, nhưng service thật tên là
 * AccountAdminService nên các nhánh lỗi nghiệp vụ bị bỏ sót. Bổ sung tay ở đây và
 * cần thêm vào workbook.</p>
 */
class AccountControllerIT extends BaseIntegrationTest {

    private static final String BASE = "/api/admin/accounts";

    @Autowired
    private UserAccountRepository accountRepo;

    private Integer idCua(String username) {
        return accountRepo.findByUsernameAndDeletedFalse(username).orElseThrow().getUserId();
    }

    // ── GET /api/admin/accounts ─────────────────────────────────────────

    /** TC-INT-AccountController-001 — SCR-06 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | GET /accounts | Admin xem danh sách → 200, đủ 8 tài khoản seed")
    void tc001_adminXemDanhSach() throws Exception {
        mvc.perform(get(BASE))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$").isArray())
           .andExpect(jsonPath("$.length()").value(8));
    }

    /** TC-INT-AccountController-002 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /accounts | sai role (DIRECTOR) → 403")
    void tc002_saiRoleXemDanhSach() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isForbidden());
    }

    // ── PUT /api/admin/accounts/{id} — đổi vai trò ──────────────────────

    /** TC-INT-AccountController-003 — SCR-07 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-003 | PUT /accounts/{id} | đổi role STAFF → TEAM_LEAD, DB đổi theo")
    void tc003_doiRoleThanhCong() throws Exception {
        Integer id = idCua("staff_02");

        mvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"TEAM_LEAD\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.roleCode").value("TEAM_LEAD"));

        Account sau = accountRepo.findById(id).orElseThrow();
        assertThat(sau.getRole().getCode()).isEqualTo("TEAM_LEAD");
    }

    /** TC-INT-AccountController-004 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-004 | PUT /accounts/{id} | sai role (DIRECTOR) → 403")
    void tc004_saiRoleDoiRole() throws Exception {
        mvc.perform(put(BASE + "/" + idCua("staff_02")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"TEAM_LEAD\"}"))
           .andExpect(status().isForbidden());
    }

    /** TC-INT-AccountController-005 — Input Validation — @NotBlank roleCode (server-side). */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | PUT /accounts/{id} | roleCode rỗng → 400")
    void tc005_roleCodeRong() throws Exception {
        mvc.perform(put(BASE + "/" + idCua("staff_02")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    // ── PATCH /{id}/lock ────────────────────────────────────────────────

    /** TC-INT-AccountController-006 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | PATCH /{id}/lock | khoá tài khoản → DB status=LOCKED")
    void tc006_khoaTaiKhoan() throws Exception {
        Integer id = idCua("staff_01");

        mvc.perform(patch(BASE + "/" + id + "/lock"))
           .andExpect(status().isOk());

        assertThat(accountRepo.findById(id).orElseThrow().getStatus()).isEqualTo("LOCKED");
    }

    /** TC-INT-AccountController-007 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-007 | PATCH /{id}/lock | sai role (DIRECTOR) → 403")
    void tc007_saiRoleKhoa() throws Exception {
        mvc.perform(patch(BASE + "/" + idCua("staff_01") + "/lock"))
           .andExpect(status().isForbidden());
    }

    // ── PATCH /{id}/reset-password ──────────────────────────────────────

    /** TC-INT-AccountController-008 — Happy path: trả mật khẩu tạm và đổi hash trong DB. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PATCH /{id}/reset-password | trả mật khẩu tạm, hash đổi")
    void tc008_resetMatKhau() throws Exception {
        Integer id = idCua("staff_01");
        String hashTruoc = accountRepo.findById(id).orElseThrow().getPasswordHash();

        mvc.perform(patch(BASE + "/" + id + "/reset-password"))
           .andExpect(status().isOk());

        assertThat(accountRepo.findById(id).orElseThrow().getPasswordHash())
                .isNotEqualTo(hashTruoc);
    }

    /** TC-INT-AccountController-009 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-009 | PATCH /{id}/reset-password | sai role (DIRECTOR) → 403")
    void tc009_saiRoleReset() throws Exception {
        mvc.perform(patch(BASE + "/" + idCua("staff_01") + "/reset-password"))
           .andExpect(status().isForbidden());
    }

    // ── PATCH /{id}/toggle-active ───────────────────────────────────────

    /** TC-INT-AccountController-010 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | PATCH /{id}/toggle-active | vô hiệu hoá → DB đổi trạng thái")
    void tc010_voHieuHoa() throws Exception {
        Integer id = idCua("staff_01");
        String truoc = accountRepo.findById(id).orElseThrow().getStatus();

        mvc.perform(patch(BASE + "/" + id + "/toggle-active"))
           .andExpect(status().isOk());

        assertThat(accountRepo.findById(id).orElseThrow().getStatus()).isNotEqualTo(truoc);
    }

    /** TC-INT-AccountController-011 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-011 | PATCH /{id}/toggle-active | sai role (DIRECTOR) → 403")
    void tc011_saiRoleToggle() throws Exception {
        mvc.perform(patch(BASE + "/" + idCua("staff_01") + "/toggle-active"))
           .andExpect(status().isForbidden());
    }

    // ── Lỗi nghiệp vụ — CHƯA có trong workbook, bổ sung tay ─────────────

    /** BỔ SUNG — Decision Table — role không tồn tại trong từ điển → 400. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-012 | PUT /accounts/{id} | roleCode không hợp lệ → 400")
    void tc012_roleKhongHopLe() throws Exception {
        mvc.perform(put(BASE + "/" + idCua("staff_02")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"KHONG_TON_TAI\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Role không hợp lệ"));
    }

    /** BỔ SUNG — Decision Table — tài khoản không tồn tại → 404. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-013 | PATCH /{id}/lock | id không tồn tại → 404")
    void tc013_taiKhoanKhongTonTai() throws Exception {
        mvc.perform(patch(BASE + "/999999/lock"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy tài khoản"));
    }

    /** BỔ SUNG — State Transition — khoá tài khoản đã bị khoá → 400. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-014 | PATCH /{id}/lock | khoá tài khoản đã khoá → 400")
    void tc014_khoaTaiKhoanDaKhoa() throws Exception {
        Integer id = idCua("staff_01");
        Account a = accountRepo.findById(id).orElseThrow();
        a.setStatus("LOCKED");
        accountRepo.save(a);

        mvc.perform(patch(BASE + "/" + id + "/lock"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Tài khoản này đã bị khoá"));
    }

    /**
     * BỔ SUNG — GBR — không được gỡ Admin ACTIVE cuối cùng.
     *
     * <p>Seed chỉ có đúng một Admin nên điều kiện này thoả sẵn: đổi role của
     * admin sang STAFF phải bị chặn, nếu không hệ thống mất lối vào phần quản trị.</p>
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-015 | PUT /accounts/{id} | gỡ Admin cuối cùng → 400")
    void tc015_khongGoDuocAdminCuoiCung() throws Exception {
        mvc.perform(put(BASE + "/" + idCua("admin")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"STAFF\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Không thể gỡ Admin đang hoạt động cuối cùng của hệ thống"));
    }
}
