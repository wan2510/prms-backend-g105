package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.NotificationRepository;

/**
 * L2 — sheet TC_TlTeamController (FT-13/33, SCR-48 — Team Lead quản lý team &
 * gán thành viên vào dự án).
 *
 * <p>Seed: tl_01 (staff_id=2) phụ trách BE_TEAM gồm staff_01 (1), chính tl_01 (2)
 * và staff_02 (8). pm_01 (staff_id=3) KHÔNG thuộc team này — dùng làm ca "người
 * ngoài team".</p>
 *
 * <p>Hai điểm chỉ integration test bắt được, đều nằm ở đây:</p>
 * <ul>
 *   <li>Phạm vi dữ liệu theo team ({@code requireTeamMember}) — TL đúng vai trò
 *       nhưng vẫn bị 403 khi động vào người của team khác. Kiểm thử đơn vị mock
 *       repository sẽ không phát hiện lỗi ở truy vấn phân nhánh này.</li>
 *   <li>Gán việc kéo theo 2 hiệu ứng phụ ở bảng khác: sinh Allocation với
 *       %effort TÍNH TỪ số giờ (không nhận từ form) và bắn thông báo FT-22 cho
 *       nhân sự được gán.</li>
 * </ul>
 */
class TlTeamControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/tl/team";

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private NotificationRepository notificationRepo;

    /** Khoảng 30 ngày kể từ hôm nay — luôn chứa ngày công nên quy đổi giờ → % được. */
    private String ganViec(int staffId, long projectId, String plannedHours) {
        return """
               {"staffId":%d,"projectId":%d,"plannedHours":%s,
                "startDate":"%s","endDate":"%s","syncToAzure":false}
               """.formatted(staffId, projectId, plannedHours,
                             LocalDate.now(), LocalDate.now().plusDays(29));
    }

    // ── đọc danh sách ───────────────────────────────────────────────────

    /** TC-001 — Happy path: đúng 3 người thuộc team của tl_01. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-001 | GET /tl/team/members | → 200 + 3 thành viên BE_TEAM")
    void tc001_thanhVienTeam() throws Exception {
        mvc.perform(get(EP + "/members"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(3))
           .andExpect(jsonPath("$[0].totalAllocationPercent").value(0));
    }

    /**
     * TC-002 — SCR-48: danh sách ứng viên hẹp hơn danh sách thành viên — chỉ
     * người mang vai trò STAFF (2 người), loại chính TL ra.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /tl/team/staff-candidates | → 200 + chỉ 2 người role STAFF")
    void tc002_ungVien() throws Exception {
        mvc.perform(get(EP + "/staff-candidates"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-003 — Happy path. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-003 | GET /tl/team/projects | → 200 + 1 dự án chưa xoá")
    void tc003_duAnGanDuoc() throws Exception {
        mvc.perform(get(EP + "/projects"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-004 — Security: quyền khai ở cấp class nên mọi endpoint đều chỉ TL. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | GET /tl/team/members | sai role (PM) → 403")
    void tc004_saiRole() throws Exception {
        mvc.perform(get(EP + "/members")).andExpect(status().isForbidden());
    }

    /** TC-005 — NFR-SEC01. */
    @Test
    @DisplayName("TC-005 | GET /tl/team/members | không có phiên → 401")
    void tc005_chuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/members")).andExpect(status().isUnauthorized());
    }

    // ── phân công của một thành viên ────────────────────────────────────

    /** TC-006 — Happy path: thành viên chưa có phân công → mảng rỗng. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-006 | GET /tl/team/members/1/assignments | → 200 + []")
    void tc006_phanCongThanhVien() throws Exception {
        mvc.perform(get(EP + "/members/1/assignments"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /**
     * TC-007 — Phạm vi dữ liệu: pm_01 (staff_id=3) không thuộc team của tl_01.
     * Đúng vai trò TEAM_LEAD nhưng vẫn bị chặn — đây là tầng kiểm soát thứ hai
     * nằm ở service, không phải ở @PreAuthorize.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-007 | GET /tl/team/members/3/assignments | người ngoài team → 403")
    void tc007_nguoiNgoaiTeam() throws Exception {
        mvc.perform(get(EP + "/members/3/assignments"))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Nhân sự này không thuộc team bạn phụ trách"));
    }

    /** TC-008 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-008 | GET /tl/team/members/9999/assignments | không tồn tại → 404")
    void tc008_nhanSuKhongTonTai() throws Exception {
        mvc.perform(get(EP + "/members/9999/assignments"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy nhân sự"));
    }

    // ── gán vào dự án ───────────────────────────────────────────────────

    /**
     * TC-009 — Happy path. Kiểm ba hiệu ứng của một lần gán: tạo Allocation,
     * %effort được TÍNH từ plannedHours (form không gửi phần trăm), và nhân sự
     * nhận thông báo in-app (FT-22).
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-009 | POST /tl/team/assignments | hợp lệ → 201 + Allocation + thông báo cho nhân sự")
    void tc009_ganViec() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(1, 1, "40")))
           .andExpect(status().isCreated());

        var phanCong = assignmentRepo.findAllByStaffOrderByStartDateDesc(1);
        assertThat(phanCong).hasSize(1);
        assertThat(phanCong.get(0).getAllocationPercent())
                .as("%effort phải được tính từ số giờ, không nhận từ form")
                .isNotNull()
                .isGreaterThan(java.math.BigDecimal.ZERO);
        assertThat(phanCong.get(0).getStatus()).isEqualTo("Active");

        // account_id của staff_01 là 1 (xem seed)
        assertThat(notificationRepo.findByRecipient_UserIdOrderByCreatedAtDesc(1))
                .as("FT-22: nhân sự được gán phải nhận thông báo")
                .isNotEmpty();
    }

    /** TC-010 — Lỗi nghiệp vụ: ngày kết thúc trước ngày bắt đầu. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-010 | POST /tl/team/assignments | endDate < startDate → 400")
    void tc010_ngayNguoc() throws Exception {
        String body = """
                      {"staffId":1,"projectId":1,"plannedHours":40,
                       "startDate":"%s","endDate":"%s","syncToAzure":false}
                      """.formatted(LocalDate.now(), LocalDate.now().minusDays(5));

        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày kết thúc phải >= ngày bắt đầu"));
    }

    /** TC-011 — Lỗi nghiệp vụ: số giờ phải > 0 mới quy đổi được ra %effort. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-011 | POST /tl/team/assignments | plannedHours = 0 → 400")
    void tc011_soGioBangKhong() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(1, 1, "0")))
           .andExpect(status().isBadRequest());
    }

    /** TC-012 — Phạm vi dữ liệu: không gán được người của team khác. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-012 | POST /tl/team/assignments | gán người ngoài team → 403 + không tạo bản ghi")
    void tc012_ganNguoiNgoaiTeam() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(3, 1, "40")))
           .andExpect(status().isForbidden());

        assertThat(assignmentRepo.findAllByStaffOrderByStartDateDesc(3)).isEmpty();
    }

    /** TC-013 — Lỗi nghiệp vụ: dự án không tồn tại. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-013 | POST /tl/team/assignments | projectId=9999 → 404")
    void tc013_duAnKhongTonTai() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(1, 9999, "40")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy dự án"));
    }

    /** TC-014 — Input Validation: body rỗng. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-014 | POST /tl/team/assignments | body rỗng → 400")
    void tc014_bodyRong() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.staffId").value("staffId là bắt buộc"));
    }

    /** TC-015 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-015 | POST /tl/team/assignments | sai role (RM) → 403")
    void tc015_saiRoleGan() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(1, 1, "40")))
           .andExpect(status().isForbidden());
    }

    // ── gỡ phân công ────────────────────────────────────────────────────

    /** TC-016 — Happy path: gỡ là XOÁ MỀM (deleted=true + status Cancelled). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-016 | DELETE /tl/team/assignments/{id} | → 204 + xoá mềm, status Cancelled")
    void tc016_goPhanCong() throws Exception {
        mvc.perform(post(EP + "/assignments").contentType(MediaType.APPLICATION_JSON)
                        .content(ganViec(1, 1, "40")))
           .andExpect(status().isCreated());
        Long id = assignmentRepo.findAllByStaffOrderByStartDateDesc(1).get(0).getAssignmentId();

        mvc.perform(delete(EP + "/assignments/" + id))
           .andExpect(status().isNoContent());

        var sauKhiGo = assignmentRepo.findById(id).orElseThrow();
        assertThat(sauKhiGo.isDeleted()).isTrue();
        assertThat(sauKhiGo.getStatus()).isEqualTo("Cancelled");
    }

    /** TC-017 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-017 | DELETE /tl/team/assignments/9999 | không tồn tại → 404")
    void tc017_goKhongTonTai() throws Exception {
        mvc.perform(delete(EP + "/assignments/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy phân công"));
    }

    /** TC-018 — NFR-SEC01. */
    @Test
    @DisplayName("TC-018 | DELETE /tl/team/assignments/1 | không có phiên → 401")
    void tc018_goChuaDangNhap() throws Exception {
        mvc.perform(delete(EP + "/assignments/1")).andExpect(status().isUnauthorized());
    }
}
