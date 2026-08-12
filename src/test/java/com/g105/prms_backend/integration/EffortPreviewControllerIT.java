package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_EffortPreviewController.
 *
 * <p>Endpoint thuần tính toán: nhận số giờ + khoảng ngày, trả về phần trăm mà hệ
 * thống SẼ sinh ra nếu người dùng bấm lưu. Không đọc và không ghi dữ liệu của bất
 * kỳ nhân sự nào, nên mở cho mọi vai trò đã đăng nhập.</p>
 *
 * <p>Mốc dùng chung: 02/03/2026 (thứ Hai) → 06/03/2026 (thứ Sáu) = 5 ngày công,
 * trần 5 × 8 = 40 giờ. Chọn khoảng cố định để kết quả không đổi theo ngày chạy.</p>
 *
 * <p>Điểm thiết kế đáng chú ý: vượt trần KHÔNG trả lỗi mà trả cờ
 * {@code exceedsCapacity}, để form hiện cảnh báo ngay trong lúc gõ thay vì chỉ
 * báo khi bấm lưu (TC-003).</p>
 */
class EffortPreviewControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/effort/preview";
    private static final String TU = "2026-03-02"; // thứ Hai
    private static final String DEN = "2026-03-06"; // thứ Sáu

    /** TC-001 — Happy path: 40 giờ trên đúng trần của tuần → 100%. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /effort/preview | 40 giờ / 5 ngày công → 200 + 100%, chưa vượt trần")
    void tc001_quyDoiGioRaPhanTram() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40").param("from", TU).param("to", DEN))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.workingDays").value(5))
           .andExpect(jsonPath("$.standardHoursPerDay").value(8))
           .andExpect(jsonPath("$.maxPlannedHours").value(40))
           .andExpect(jsonPath("$.effortPercent").value(100))
           .andExpect(jsonPath("$.exceedsCapacity").value(false));
    }

    /** TC-002 — Nửa trần → 50%. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /effort/preview | 20 giờ / 5 ngày công → 50%")
    void tc002_nuaTran() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "20").param("from", TU).param("to", DEN))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.effortPercent").value(50))
           .andExpect(jsonPath("$.exceedsCapacity").value(false));
    }

    /**
     * TC-003 — Vượt trần vẫn trả 200 kèm cờ cảnh báo, KHÔNG ném lỗi. Đây là khác
     * biệt cố ý so với lúc lưu thật (lúc đó mới chặn bằng 400).
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | GET /effort/preview | 80 giờ / trần 40 → 200 + exceedsCapacity = true")
    void tc003_vuotTranVanTra200() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "80").param("from", TU).param("to", DEN))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.effortPercent").value(200))
           .andExpect(jsonPath("$.exceedsCapacity").value(true));
    }

    /** TC-004 — Boundary: đúng bằng trần thì chưa coi là vượt. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /effort/preview | đúng bằng trần → exceedsCapacity = false")
    void tc004_dungBangTran() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40").param("from", TU).param("to", DEN))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.exceedsCapacity").value(false));
    }

    /** TC-005 — Boundary: hơn trần 0.01 giờ đã bật cờ cảnh báo. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | GET /effort/preview | vượt trần 0.01 giờ → exceedsCapacity = true")
    void tc005_vuotTranMotChut() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40.01").param("from", TU).param("to", DEN))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.exceedsCapacity").value(true));
    }

    /** TC-006 — Cuối tuần bị loại khỏi mẫu số: khoảng 7 ngày vẫn chỉ có 5 ngày công. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /effort/preview | trọn 1 tuần (T2→CN) → vẫn 5 ngày công")
    void tc006_cuoiTuanKhongTinh() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40")
                        .param("from", TU).param("to", "2026-03-08"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.workingDays").value(5))
           .andExpect(jsonPath("$.maxPlannedHours").value(40));
    }

    /** TC-007 — Boundary: một ngày công duy nhất → trần 8 giờ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-007 | GET /effort/preview | from = to (1 ngày công) → trần 8 giờ")
    void tc007_motNgay() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "8").param("from", TU).param("to", TU))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.workingDays").value(1))
           .andExpect(jsonPath("$.maxPlannedHours").value(8))
           .andExpect(jsonPath("$.effortPercent").value(100));
    }

    /** TC-008 — Lỗi nghiệp vụ: khoảng ngày đảo ngược. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | GET /effort/preview | to < from → 400")
    void tc008_ngayNguoc() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40").param("from", DEN).param("to", TU))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày kết thúc phải sau hoặc bằng ngày bắt đầu"));
    }

    /** TC-009 — Thiếu tham số bắt buộc. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | GET /effort/preview | thiếu plannedHours → 400")
    void tc009_thieuThamSo() throws Exception {
        mvc.perform(get(EP).param("from", TU).param("to", DEN))
           .andExpect(status().isBadRequest());
    }

    /** TC-010 — Input Validation: ngày sai định dạng. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-010 | GET /effort/preview | from = 02-03-2026 → 400")
    void tc010_ngaySaiDinhDang() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40")
                        .param("from", "02-03-2026").param("to", DEN))
           .andExpect(status().isBadRequest());
    }

    /** TC-011 — Input Validation: số giờ không phải số. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-011 | GET /effort/preview | plannedHours = abc → 400")
    void tc011_soGioKhongPhaiSo() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "abc").param("from", TU).param("to", DEN))
           .andExpect(status().isBadRequest());
    }

    /** TC-012 — Mở cho mọi vai trò đã đăng nhập: Staff cũng xem trước được. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-012 | GET /effort/preview | Staff → 200 (phép tính thuần, không lộ dữ liệu ai)")
    void tc012_staffCungGoiDuoc() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40").param("from", TU).param("to", DEN))
           .andExpect(status().isOk());
    }

    /** TC-013 — NFR-SEC01. */
    @Test
    @DisplayName("TC-013 | GET /effort/preview | không có phiên → 401")
    void tc013_chuaDangNhap() throws Exception {
        mvc.perform(get(EP).param("plannedHours", "40").param("from", TU).param("to", DEN))
           .andExpect(status().isUnauthorized());
    }
}
