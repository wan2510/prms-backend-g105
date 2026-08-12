package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.repository.SystemConfigRepository;
import com.g105.prms_backend.service.EffortSettingsService;

/**
 * L2 — sheet TC_SystemConfigController (SCR-53 — Admin cấu hình Azure DevOps &
 * tham số mô hình effort).
 *
 * <p><b>Luật quan trọng nhất:</b> PAT không bao giờ được trả về dạng plaintext.
 * DTO chỉ có {@code patMasked} (••••••••+4 ký tự cuối) và cờ {@code patSet};
 * TC-005 kiểm chính xác điều đó bằng cách so nội dung phản hồi với token vừa gửi.</p>
 *
 * <p><b>Vì sao có {@link #lamMoiBoDemEffort()}:</b> {@code EffortSettingsService}
 * giữ một bộ đệm trong bộ nhớ của bean. Giao dịch test được rollback nên DB trở
 * lại như cũ, nhưng bộ đệm thì KHÔNG — nếu không xoá, test sau (ví dụ
 * {@code EffortPreviewControllerIT} vốn kỳ vọng 8 giờ/ngày) sẽ đọc phải giá trị
 * do test này ghi. Đây là loại rò rỉ trạng thái mà rollback không cứu được.</p>
 */
class SystemConfigControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/admin/system-config";

    @Autowired
    private SystemConfigRepository configRepo;

    @Autowired
    private EffortSettingsService effortSettings;

    @AfterEach
    void lamMoiBoDemEffort() {
        effortSettings.invalidate();
    }

    private String cauHinh(String org, String pat) {
        return """
               {"organization":"%s","pat":"%s","apiVersion":"7.0","syncIntervalMinutes":30}
               """.formatted(org, pat);
    }

    // ── đọc cấu hình ────────────────────────────────────────────────────

    /** TC-001 — Chưa cấu hình gì thì trả về khung rỗng, không phải lỗi. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-001 | GET /system-config | chưa cấu hình → 200 + configured=false")
    void tc001_chuaCauHinh() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.configured").value(false))
           .andExpect(jsonPath("$.patSet").value(false))
           .andExpect(jsonPath("$.organization").doesNotExist());
    }

    /** TC-002 — Security: chỉ Admin. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /system-config | sai role (DIRECTOR) → 403")
    void tc002_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /system-config | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── lưu cấu hình ────────────────────────────────────────────────────

    /** TC-004 — Happy path. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-004 | PUT /system-config | hợp lệ → 200 + ghi nhận người sửa")
    void tc004_luuCauHinh() throws Exception {
        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(cauHinh("g105-prms", "token-bi-mat-1234")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.organization").value("g105-prms"))
           .andExpect(jsonPath("$.patSet").value(true))
           .andExpect(jsonPath("$.updatedBy").value("admin"));

        assertThat(configRepo.count()).isEqualTo(1);
    }

    /**
     * TC-005 — PAT không bao giờ ra khỏi máy chủ ở dạng đọc được: phản hồi chỉ
     * chứa 4 ký tự cuối, và toàn bộ chuỗi token không được xuất hiện ở đâu trong
     * body.
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-005 | PUT /system-config | PAT chỉ trả về dạng che, không plaintext")
    void tc005_patKhongLoPlaintext() throws Exception {
        String pat = "token-bi-mat-1234";

        String body = mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(cauHinh("g105-prms", pat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patMasked").value("••••••••1234"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).as("PAT gốc không được xuất hiện trong phản hồi").doesNotContain(pat);
    }

    /**
     * TC-006 — Gửi PAT rỗng nghĩa là GIỮ NGUYÊN token cũ, để Admin đổi mỗi tên
     * tổ chức mà không phải nhập lại token (mà họ cũng không đọc lại được).
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-006 | PUT /system-config | pat rỗng → giữ nguyên token cũ")
    void tc006_patRongThiGiuNguyen() throws Exception {
        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(cauHinh("g105-prms", "token-cu-9999")))
           .andExpect(status().isOk());

        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organization\":\"to-chuc-moi\",\"pat\":\"\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.organization").value("to-chuc-moi"))
           .andExpect(jsonPath("$.patSet").value(true))
           .andExpect(jsonPath("$.patMasked").value("••••••••9999"));
    }

    /** TC-007 — Input Validation: tên tổ chức là bắt buộc. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-007 | PUT /system-config | organization rỗng → 400")
    void tc007_thieuToChuc() throws Exception {
        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organization\":\"\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.organization").value("Organization là bắt buộc"));
    }

    /** TC-008 — Boundary: chu kỳ đồng bộ dưới mức tối thiểu 5 phút. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-008 | PUT /system-config | syncIntervalMinutes = 1 → 400")
    void tc008_chuKyQuaNgan() throws Exception {
        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organization\":\"g105\",\"syncIntervalMinutes\":1}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-009 — Security. */
    @Test
    @WithMockUser(username = "hr_01", roles = "HR")
    @DisplayName("TC-009 | PUT /system-config | sai role (HR) → 403")
    void tc009_saiRoleLuu() throws Exception {
        mvc.perform(put(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(cauHinh("g105", "token")))
           .andExpect(status().isForbidden());
    }

    // ── tham số mô hình effort ──────────────────────────────────────────

    /** TC-010 — Happy path: đọc tham số đang hiệu lực kèm giá trị mặc định. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-010 | GET /system-config/effort | → 200 + 8 giờ/ngày, ngưỡng 100%")
    void tc010_docThamSoEffort() throws Exception {
        mvc.perform(get(EP + "/effort"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.standardHoursPerDay").value(8))
           .andExpect(jsonPath("$.overAllocationThreshold").value(100))
           .andExpect(jsonPath("$.planningHorizonDays").value(90));
    }

    /** TC-011 — Happy path: đổi tham số, có hiệu lực ngay không cần khởi động lại. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-011 | PUT /system-config/effort | → 200 + giá trị mới đọc lại được ngay")
    void tc011_doiThamSoEffort() throws Exception {
        mvc.perform(put(EP + "/effort").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"standardHoursPerDay":7,"overAllocationThreshold":120,
                                  "planningHorizonDays":60}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.standardHoursPerDay").value(7));

        mvc.perform(get(EP + "/effort"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.overAllocationThreshold").value(120))
           .andExpect(jsonPath("$.planningHorizonDays").value(60));
    }

    /** TC-012 — Boundary: số giờ chuẩn vượt 24. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-012 | PUT /effort | standardHoursPerDay = 25 → 400")
    void tc012_soGioVuotTran() throws Exception {
        mvc.perform(put(EP + "/effort").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"standardHoursPerDay":25,"overAllocationThreshold":100,
                                  "planningHorizonDays":90}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.standardHoursPerDay")
                   .value("Số giờ chuẩn không vượt quá 24"));
    }

    /** TC-013 — Boundary: ngưỡng quá tải dưới 50%. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-013 | PUT /effort | overAllocationThreshold = 40 → 400")
    void tc013_nguongQuaThap() throws Exception {
        mvc.perform(put(EP + "/effort").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"standardHoursPerDay":8,"overAllocationThreshold":40,
                                  "planningHorizonDays":90}
                                 """))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.overAllocationThreshold")
                   .value("Ngưỡng quá tải phải từ 50% trở lên"));
    }

    /** TC-014 — Input Validation: thiếu tham số bắt buộc. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-014 | PUT /effort | body rỗng → 400")
    void tc014_thieuThamSo() throws Exception {
        mvc.perform(put(EP + "/effort").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.standardHoursPerDay")
                   .value("Số giờ chuẩn một ngày công là bắt buộc"));
    }

    /** TC-015 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-015 | GET /system-config/effort | sai role (RM) → 403")
    void tc015_saiRoleEffort() throws Exception {
        mvc.perform(get(EP + "/effort")).andExpect(status().isForbidden());
    }

    // ── test kết nối & đồng bộ ──────────────────────────────────────────

    /**
     * TC-016 — Thử kết nối khi chưa có Organization/PAT: báo 400 "thiếu tham số",
     * KHÔNG phải 503. Khác với các endpoint thao tác Azure (trả 503 "chưa cấu
     * hình") vì đây là nút thử ngay trên form — người dùng chưa điền đủ ô thì lỗi
     * thuộc về dữ liệu nhập, không phải về tình trạng hệ thống.
     *
     * <p>Môi trường test để trống organization/PAT nên lời gọi dừng tại chỗ, không
     * bao giờ chạm tới Azure thật.
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-016 | POST /system-config/test | chưa có Organization/PAT → 400")
    void tc016_testKhiChuaCauHinh() throws Exception {
        mvc.perform(post(EP + "/test").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Thiếu Organization hoặc PAT để kiểm tra kết nối."));
    }

    /**
     * TC-017 — Gọi {@code /test} mà không gửi body: tham số khai
     * {@code required = false} nên tưởng là hợp lệ, nhưng vì không có
     * Content-Type nên request bị từ chối ở tầng chuyển đổi → 400. Ghi nhận để
     * FE luôn gửi kèm body rỗng {@code {}} thay vì bỏ trắng.
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-017 | POST /system-config/test | không gửi body → 400")
    void tc017_testKhongCoBody() throws Exception {
        mvc.perform(post(EP + "/test")).andExpect(status().isBadRequest());
    }

    /**
     * TC-017 — Manual Sync khi chưa có dự án nào liên kết Azure: KHÔNG lỗi, ghi
     * nhận SUCCESS với 0 project. Đây là chủ ý — "không có gì để đồng bộ" không
     * phải là hỏng.
     */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-018 | POST /system-config/sync | không có dự án liên kết → 200 + SUCCESS")
    void tc018_dongBoKhiKhongCoDuAn() throws Exception {
        mvc.perform(post(EP + "/sync"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.lastSyncStatus").value("SUCCESS"))
           .andExpect(jsonPath("$.lastSyncMessage").value(
                   org.hamcrest.Matchers.containsString("0/0 project")))
           .andExpect(jsonPath("$.lastSyncAt").isNotEmpty());
    }

    /** TC-018 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | POST /system-config/sync | sai role (PM) → 403")
    void tc019_saiRoleDongBo() throws Exception {
        mvc.perform(post(EP + "/sync")).andExpect(status().isForbidden());
    }

    // ── bảng dữ liệu đã đồng bộ ─────────────────────────────────────────

    /** TC-019 — Chưa đồng bộ task nào thì danh sách rỗng. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-020 | GET /system-config/synced-items | → 200 + []")
    void tc020_danhSachDaDongBo() throws Exception {
        mvc.perform(get(EP + "/synced-items"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-020 — Bảng đối chiếu dự án PRMS ↔ Azure. */
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("TC-021 | GET /system-config/project-mappings | → 200 + 1 dự án trong seed")
    void tc021_doiChieuDuAn() throws Exception {
        mvc.perform(get(EP + "/project-mappings"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-021 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-022 | GET /system-config/synced-items | sai role (DIRECTOR) → 403")
    void tc022_saiRoleXemDongBo() throws Exception {
        mvc.perform(get(EP + "/synced-items")).andExpect(status().isForbidden());
    }
}
