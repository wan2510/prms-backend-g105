package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_PmDashboardController (SCR-38 Dashboard, vai trò PM).
 *
 * <p>Con số kỳ vọng suy từ seed-test.sql: pm_01 sở hữu đúng 1 dự án, chưa có
 * phân công hay xung đột nào.</p>
 *
 * <p>Chưa kiểm được phạm vi dữ liệu giữa hai PM (PM này không thấy dự án của PM
 * kia) vì seed mới có một PM. Cần thêm pm_02 vào seed — đã ghi vào Notes của
 * workbook.</p>
 */
class PmDashboardControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/pm/dashboard";

    /** TC-INT-PmDashboardController-001 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /pm/dashboard | PM → 200 + 1 dự án sở hữu")
    void tc001_happyPath() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.managedProjectsCount").value(1))
           .andExpect(jsonPath("$.activeAssignmentCount").value(0))
           .andExpect(jsonPath("$.openConflictCount").value(0))
           .andExpect(jsonPath("$.pendingApprovalCount").value(0));
    }

    /** TC-INT-PmDashboardController-002 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-002 | GET /pm/dashboard | sai role (RM) → 403")
    void tc002_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-INT-PmDashboardController-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /pm/dashboard | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }
}
