package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * L2 — sheet TC_AzureDevOpsController (FE-05 — PM thao tác trực tiếp với Azure DevOps).
 *
 * <p><b>Phạm vi kiểm thử ở tầng này CỐ Ý hẹp.</b> Mọi endpoint trừ
 * {@code /status} đều gọi ra dịch vụ Azure DevOps thật qua mạng. Môi trường test
 * đặt {@code azure.devops.organization=} và {@code azure.devops.pat=} rỗng nên
 * {@code isConfigured()} trả false và client chặn ngay tại chỗ bằng 503 — test
 * không bao giờ chạm tới mạng ngoài.</p>
 *
 * <p>Vì vậy các test dưới đây kiểm ba thứ, đều là hành vi của HỆ THỐNG chứ không
 * phải của Azure:</p>
 * <ul>
 *   <li>Cờ {@code configured} để giao diện ẩn/hiện phần Azure (TC-001).</li>
 *   <li>Chưa cấu hình thì trả <b>503 kèm thông báo rõ ràng</b>, không phải 500
 *       (TC-002 → TC-005) — đúng tinh thần GBR-08: lỗi tích hợp không được giả
 *       dạng lỗi hệ thống.</li>
 *   <li>Phân quyền: toàn bộ controller chỉ dành cho PM (TC-006, TC-007).</li>
 * </ul>
 *
 * <p>Đường đi thật (tạo/sửa work item trên Azure) thuộc phạm vi kiểm thử tích hợp
 * ngoài — cần một tổ chức Azure dùng riêng cho kiểm thử, không nên gắn vào bộ
 * test chạy mỗi lần build.</p>
 */
class AzureDevOpsControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/pm/azure";

    /** TC-001 — Cờ cho FE biết có nên hiện phần Azure không. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /pm/azure/status | chưa cấu hình → 200 + configured=false")
    void tc001_trangThaiCauHinh() throws Exception {
        mvc.perform(get(EP + "/status"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.configured").value(false));
    }

    /**
     * TC-002 — Chưa cấu hình thì báo 503 kèm hướng dẫn cụ thể (Admin cần nhập
     * Organization + PAT ở màn System Config), thay vì để lỗi mạng nổ thành 500.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /pm/azure/projects | chưa cấu hình → 503 + thông báo hướng dẫn")
    void tc002_danhSachDuAnKhiChuaCauHinh() throws Exception {
        mvc.perform(get(EP + "/projects"))
           .andExpect(status().isServiceUnavailable())
           .andExpect(jsonPath("$.message").value(
                   "Azure DevOps chưa được cấu hình. Admin cần nhập Organization + PAT ở màn System Config."));
    }

    /** TC-003 — Cùng cách xử lý cho việc đọc work item. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | GET /projects/{p}/work-items | chưa cấu hình → 503")
    void tc003_docWorkItem() throws Exception {
        mvc.perform(get(EP + "/projects/PRJ-TEST/work-items"))
           .andExpect(status().isServiceUnavailable());
    }

    /** TC-004 — Và cho việc tạo work item. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | POST /projects/{p}/work-items | chưa cấu hình → 503")
    void tc004_taoWorkItem() throws Exception {
        mvc.perform(post(EP + "/projects/PRJ-TEST/work-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"workItemType":"Task","title":"Viet API","description":"Mo ta"}
                                 """))
           .andExpect(status().isServiceUnavailable());
    }

    /** TC-005 — Và cho việc cập nhật work item. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | PATCH /work-items/{id} | chưa cấu hình → 503")
    void tc005_capNhatWorkItem() throws Exception {
        mvc.perform(patch(EP + "/work-items/123").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Doi ten\",\"state\":\"Doing\"}"))
           .andExpect(status().isServiceUnavailable());
    }

    /**
     * TC-006 — Security: quyền khai ở cấp class nên áp cho cả {@code /status}.
     * Admin là người CẤU HÌNH Azure nhưng không dùng được các endpoint thao tác
     * này — ghi nhận theo đúng thiết kế hiện tại.
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | GET /pm/azure/status | sai role (ADMIN) → 403")
    void tc006_adminKhongDungDuoc() throws Exception {
        mvc.perform(get(EP + "/status")).andExpect(status().isForbidden());
    }

    /** TC-007 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-007 | GET /pm/azure/projects | sai role (TL) → 403")
    void tc007_saiRole() throws Exception {
        mvc.perform(get(EP + "/projects")).andExpect(status().isForbidden());
    }

    /** TC-008 — NFR-SEC01. */
    @Test
    @DisplayName("TC-008 | GET /pm/azure/status | không có phiên → 401")
    void tc008_chuaDangNhap() throws Exception {
        mvc.perform(get(EP + "/status")).andExpect(status().isUnauthorized());
    }
}
