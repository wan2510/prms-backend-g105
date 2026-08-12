package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_DirectorDashboardController (SCR-38 Dashboard, vai trò Director).
 *
 * <p>Con số kỳ vọng suy từ seed-test.sql: 1 dự án, chưa có escalation nào.</p>
 */
class DirectorDashboardControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/director/dashboard";

    /** TC-INT-DirectorDashboardController-001 — Happy path. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-001 | GET /director/dashboard | Director → 200 + 1 dự án, 0 escalation")
    void tc001_happyPath() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.projectsCount").value(1))
           .andExpect(jsonPath("$.escalationsCount").value(0))
           .andExpect(jsonPath("$.recentReports").isArray())
           .andExpect(jsonPath("$.pendingHiringRequests").isArray());
    }

    /** TC-INT-DirectorDashboardController-002 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /director/dashboard | sai role (PM) → 403")
    void tc002_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-INT-DirectorDashboardController-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /director/dashboard | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }
}
