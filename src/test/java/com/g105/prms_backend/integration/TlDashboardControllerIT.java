package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_TlDashboardController (SCR-38 Dashboard, vai trò Team Lead).
 *
 * <p>Con số kỳ vọng suy từ seed-test.sql: phòng ban BE_TEAM do tl_01 phụ trách
 * gồm staff_01, staff_02 và chính tl_01 — truy vấn countByTeamLead đếm theo
 * quan hệ staff.team.teamLead nên tính cả trưởng nhóm, ra 3.</p>
 */
class TlDashboardControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/tl/dashboard";

    /** TC-INT-TlDashboardController-001 — Happy path. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-001 | GET /tl/dashboard | TL → 200 + team 3 người, 0 yêu cầu")
    void tc001_happyPath() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.teamMemberCount").value(3))
           .andExpect(jsonPath("$.openSkillRequestCount").value(0))
           .andExpect(jsonPath("$.teamConflictCount").value(0))
           .andExpect(jsonPath("$.pendingEvaluationCount").value(0));
    }

    /** TC-INT-TlDashboardController-002 — Security. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-002 | GET /tl/dashboard | sai role (STAFF) → 403")
    void tc002_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-INT-TlDashboardController-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /tl/dashboard | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }
}
