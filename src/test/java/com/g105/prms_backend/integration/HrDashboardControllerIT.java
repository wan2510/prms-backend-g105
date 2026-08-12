package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_HrDashboardController (SCR-38 Dashboard, vai trò HR).
 *
 * <p>Con số kỳ vọng suy từ seed-test.sql: 8 nhân sự, tất cả ACTIVE, chưa có
 * yêu cầu kỹ năng hay đơn nghỉ phép nào.</p>
 */
class HrDashboardControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/hr/dashboard";

    /** TC-INT-HrDashboardController-001 — Happy path. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-001 | GET /hr/dashboard | HR → 200 + 8 nhân sự, 0 nghỉ việc")
    void tc001_happyPath() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalStaff").value(8))
           .andExpect(jsonPath("$.activeStaff").value(8))
           .andExpect(jsonPath("$.inactiveStaff").value(0))
           .andExpect(jsonPath("$.pendingSkillRequests").value(0))
           .andExpect(jsonPath("$.staffOnLeaveToday").value(0));
    }

    /** TC-INT-HrDashboardController-002 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /hr/dashboard | sai role (TL) → 403")
    void tc002_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-INT-HrDashboardController-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /hr/dashboard | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }
}
