package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_AdminDashboardController (SCR-38 Dashboard, vai trò Admin).
 *
 * <p>Con số kỳ vọng suy ra trực tiếp từ seed-test.sql: 8 tài khoản, 1 project type
 * đang bật, chưa có report type nào. Nếu ai sửa seed thì các test này phải sửa theo —
 * đó là chủ ý, để seed và test luôn khớp nhau.</p>
 */
class AdminDashboardControllerIT extends BaseIntegrationTest {

    // ── GET /api/admin/dashboard/stats ──────────────────────────────────

    /** TC-001 — Happy path: số liệu tổng quan khớp seed. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | GET /admin/dashboard/stats | Admin → 200 + số liệu khớp seed")
    void tc001_adminXemThongKe() throws Exception {
        mvc.perform(get("/api/admin/dashboard/stats"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalUsers").value(8))
           .andExpect(jsonPath("$.totalProjectTypes").value(1))
           .andExpect(jsonPath("$.totalReportTypes").value(0));
    }

    /** TC-002 — Security: role khác Admin bị chặn. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /admin/dashboard/stats | sai role (DIRECTOR) → 403")
    void tc002_saiRoleXemThongKe() throws Exception {
        mvc.perform(get("/api/admin/dashboard/stats"))
           .andExpect(status().isForbidden());
    }

    /** TC-003 — Security: chưa đăng nhập (NFR-SEC01). */
    @Test
    @DisplayName("TC-003 | GET /admin/dashboard/stats | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get("/api/admin/dashboard/stats"))
           .andExpect(status().isUnauthorized());
    }

    // ── GET /api/admin/audit-logs ───────────────────────────────────────

    /** TC-004 — Happy path: trả mảng, dùng page/size mặc định. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | GET /admin/audit-logs | Admin → 200 + mảng")
    void tc004_adminXemNhatKy() throws Exception {
        mvc.perform(get("/api/admin/audit-logs"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$").isArray());
    }

    /** TC-005 — Boundary: truyền page/size tường minh vẫn hợp lệ. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | GET /admin/audit-logs?page=0&size=5 | → 200")
    void tc005_phanTrangTuongMinh() throws Exception {
        mvc.perform(get("/api/admin/audit-logs").param("page", "0").param("size", "5"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$").isArray());
    }

    /**
     * TC-006 — Input Validation: page sai kiểu.
     *
     * <p>Trước bản vá GlobalExceptionHandler, trường hợp này trả 500 vì
     * MethodArgumentTypeMismatchException rơi vào handler bắt-tất-cả.</p>
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | GET /admin/audit-logs?page=abc | sai kiểu → 400")
    void tc006_pageSaiKieu() throws Exception {
        mvc.perform(get("/api/admin/audit-logs").param("page", "abc"))
           .andExpect(status().isBadRequest());
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-007 | GET /admin/audit-logs | sai role (HR) → 403")
    void tc007_saiRoleXemNhatKy() throws Exception {
        mvc.perform(get("/api/admin/audit-logs"))
           .andExpect(status().isForbidden());
    }
}
