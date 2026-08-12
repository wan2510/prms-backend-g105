package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_StaffSelfController (SCR-37 "Công việc của tôi", SCR-38 Dashboard Staff).
 *
 * <p>Đặc thù của controller này: dữ liệu LUÔN tự giới hạn về người đang đăng nhập
 * (service lấy staffId từ phiên, không nhận staffId qua tham số). Vì vậy không có
 * test "xem trộm dữ liệu người khác" — không tồn tại đường để thử.</p>
 *
 * <p>Ba endpoint đầu để {@code isAuthenticated()} chứ không giới hạn vai trò, vì
 * TL/PM cũng là nhân sự và cũng có phân công của riêng mình. Riêng
 * {@code /dashboard} chỉ mở cho STAFF.</p>
 *
 * <p>Seed không có phân công nào, nên happy path ở đây kiểm tra "trả về danh sách
 * rỗng đúng cách" — tức endpoint không nổ khi nhân sự chưa được phân việc.</p>
 */
class StaffSelfControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/staff";

    // ── /my-assignments ─────────────────────────────────────────────────

    /** TC-001 — Happy path: chưa có phân công thì trả mảng rỗng, không phải lỗi. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /staff/my-assignments | Staff chưa có phân công → 200 + []")
    void tc001_phanCongCuaToi() throws Exception {
        mvc.perform(get(EP + "/my-assignments"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — SCR-37 "All (authenticated)": TL cũng xem được phân công của chính mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /staff/my-assignments | TL cũng gọi được → 200")
    void tc002_moiRoleDeuGoiDuoc() throws Exception {
        mvc.perform(get(EP + "/my-assignments")).andExpect(status().isOk());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /staff/my-assignments | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/my-assignments")).andExpect(status().isUnauthorized());
    }

    // ── /my-schedule ────────────────────────────────────────────────────

    /** TC-004 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-004 | GET /staff/my-schedule | → 200 + [] (chỉ phân công đang/sắp diễn ra)")
    void tc004_lichSapToi() throws Exception {
        mvc.perform(get(EP + "/my-schedule"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-005 — NFR-SEC01. */
    @Test
    @DisplayName("TC-005 | GET /staff/my-schedule | không có phiên → 401")
    void tc005_lichChuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/my-schedule")).andExpect(status().isUnauthorized());
    }

    // ── /my-effort-timeline ─────────────────────────────────────────────

    /**
     * TC-006 — Happy path không truyền tham số: mặc định lấy từ ngày đầu tháng
     * hiện tại tới 3 tháng sau. Kiểm tra luôn giá trị mặc định vì đây là hợp đồng
     * giữa BE và biểu đồ tải ở FE.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-006 | GET /staff/my-effort-timeline | không tham số → 200 + mặc định đầu tháng → +3 tháng")
    void tc006_daiTaiMacDinh() throws Exception {
        LocalDate dauThang = LocalDate.now().withDayOfMonth(1);

        mvc.perform(get(EP + "/my-effort-timeline"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.staffId").value(1))
           .andExpect(jsonPath("$.fromDate").value(dauThang.toString()))
           .andExpect(jsonPath("$.toDate").value(dauThang.plusMonths(3).toString()))
           .andExpect(jsonPath("$.reservedSegments").exists())
           .andExpect(jsonPath("$.plannedSegments").exists());
    }

    /** TC-007 — Happy path có tham số: khoảng thời gian được tôn trọng nguyên vẹn. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-007 | GET /staff/my-effort-timeline?from&to | → 200 + đúng khoảng đã truyền")
    void tc007_daiTaiCoThamSo() throws Exception {
        mvc.perform(get(EP + "/my-effort-timeline")
                        .param("from", "2026-01-01").param("to", "2026-03-31"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.fromDate").value("2026-01-01"))
           .andExpect(jsonPath("$.toDate").value("2026-03-31"));
    }

    /** TC-008 — Lỗi nghiệp vụ: khoảng thời gian đảo ngược. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-008 | GET /staff/my-effort-timeline | to < from → 400")
    void tc008_khoangThoiGianNguoc() throws Exception {
        mvc.perform(get(EP + "/my-effort-timeline")
                        .param("from", "2026-03-31").param("to", "2026-01-01"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message")
                   .value("Khoảng thời gian không hợp lệ: ngày kết thúc trước ngày bắt đầu"));
    }

    /**
     * TC-009 — Input Validation: ngày sai định dạng. Trước khi bổ sung handler
     * cho MethodArgumentTypeMismatchException, trường hợp này trả 500.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | GET /staff/my-effort-timeline?from=31-03-2026 | sai định dạng → 400")
    void tc009_ngaySaiDinhDang() throws Exception {
        mvc.perform(get(EP + "/my-effort-timeline").param("from", "31-03-2026"))
           .andExpect(status().isBadRequest());
    }

    /** TC-010 — NFR-SEC01. */
    @Test
    @DisplayName("TC-010 | GET /staff/my-effort-timeline | không có phiên → 401")
    void tc010_daiTaiChuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/my-effort-timeline")).andExpect(status().isUnauthorized());
    }

    // ── /dashboard (SCR-38) ─────────────────────────────────────────────

    /** TC-011 — Happy path: nhân sự chưa có việc thì mọi chỉ số bằng 0. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | GET /staff/dashboard | Staff → 200 + 4 chỉ số đều 0")
    void tc011_dashboard() throws Exception {
        mvc.perform(get(EP + "/dashboard"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.activeProjectCount").value(0))
           .andExpect(jsonPath("$.totalAllocationPercent").value(0))
           .andExpect(jsonPath("$.upcomingAssignmentCount").value(0))
           .andExpect(jsonPath("$.openSkillRequestCount").value(0));
    }

    /** TC-012 — Security: dashboard này chỉ dành cho STAFF, khác 3 endpoint trên. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-012 | GET /staff/dashboard | sai role (TL) → 403")
    void tc012_dashboardSaiRole() throws Exception {
        mvc.perform(get(EP + "/dashboard")).andExpect(status().isForbidden());
    }

    /** TC-013 — NFR-SEC01. */
    @Test
    @DisplayName("TC-013 | GET /staff/dashboard | không có phiên → 401")
    void tc013_dashboardChuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/dashboard")).andExpect(status().isUnauthorized());
    }
}
