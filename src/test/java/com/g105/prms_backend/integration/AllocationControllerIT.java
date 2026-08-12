package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_AllocationController (SCR-13 Staff Work List, SCR-17 Staff Profile).
 *
 * <p>Controller này CHỈ ĐỌC. Các endpoint mutation POST/PUT/DELETE đã được gỡ bỏ
 * theo FDS: allocation chỉ sinh ra qua luồng PM → TL (SCR-47/48), RM không tự tạo.</p>
 *
 * <p>Hai điểm ghi nhận lệch, xem {@code docs/BUGS_FROM_IT.md}:</p>
 * <ul>
 *   <li>TC-009 — {@code /timeline} bắt buộc truyền startDate/endDate nhưng service
 *       KHÔNG dùng tới (B-09).</li>
 *   <li>TC-010 — {@code remainingPercent} luôn ra 100% dù nhân sự đã bị phân bổ
 *       kín, vì phép tính tải chỉ đọc task mà bỏ qua allocation (B-02).</li>
 * </ul>
 */
class AllocationControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/allocations";

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    /** Hôm nay là 2026-08-12 khi bộ test này được viết; các mốc dưới chọn quanh đó. */
    private void phanBo(int staffId, LocalDate tu, LocalDate den, String phanTram) {
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationPercent(new BigDecimal(phanTram))
                .startDate(tu)
                .endDate(den)
                .status("ACTIVE")
                .deleted(false)
                .build());
    }

    private LocalDate truoc(int ngay) {
        return LocalDate.now().minusDays(ngay);
    }

    private LocalDate sau(int ngay) {
        return LocalDate.now().plusDays(ngay);
    }

    // ── danh sách phân bổ ───────────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | GET /allocations | RM → 200 + [] (seed chưa có phân bổ)")
    void tc001_danhSachRong() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /**
     * TC-002 — Trạng thái hiển thị được TÍNH từ khoảng ngày so với hôm nay, không
     * lấy từ cột status trong DB (cả 3 bản ghi dưới đây đều lưu "ACTIVE").
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-002 | GET /allocations | trạng thái suy từ ngày: ACTIVE / UPCOMING / ENDED")
    void tc002_trangThaiTinhTheoNgay() throws Exception {
        phanBo(1, truoc(30), sau(30), "50");   // đang chạy
        phanBo(2, sau(10), sau(60), "50");     // chưa bắt đầu
        phanBo(8, truoc(90), truoc(30), "50"); // đã kết thúc

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(3))
           .andExpect(jsonPath("$[?(@.staffId == 1)].status").value("ACTIVE"))
           .andExpect(jsonPath("$[?(@.staffId == 2)].status").value("UPCOMING"))
           .andExpect(jsonPath("$[?(@.staffId == 8)].status").value("ENDED"));
    }

    /** TC-003 — Lọc theo dự án. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-003 | GET /allocations?projectId=1 | → 200 + đúng dự án")
    void tc003_locTheoDuAn() throws Exception {
        phanBo(1, truoc(30), sau(30), "50");

        mvc.perform(get(EP).param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(get(EP).param("projectId", "9999"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-004 — Tìm theo tên nhân sự (không phân biệt hoa thường). */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-004 | GET /allocations?search=staff 01 | → 200 + đúng 1 kết quả")
    void tc004_timTheoTen() throws Exception {
        phanBo(1, truoc(30), sau(30), "50");
        phanBo(2, truoc(30), sau(30), "50");

        mvc.perform(get(EP).param("search", "staff 01"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffName").value("Test Staff 01"));
    }

    /** TC-005 — Tìm theo tên dự án cũng phải khớp. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-005 | GET /allocations?search=Alpha | tìm theo tên dự án → 200 + 2")
    void tc005_timTheoTenDuAn() throws Exception {
        phanBo(1, truoc(30), sau(30), "50");
        phanBo(2, truoc(30), sau(30), "50");

        mvc.perform(get(EP).param("search", "Alpha"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-006 — Security: chỉ RM. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /allocations | sai role (PM) → 403")
    void tc006_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /allocations | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── timeline ────────────────────────────────────────────────────────

    /** TC-008 — Happy path: timeline trả về mọi nhân sự, kể cả người chưa có việc. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | GET /allocations/timeline | → 200 + đủ 8 nhân sự")
    void tc008_timeline() throws Exception {
        mvc.perform(get(EP + "/timeline")
                        .param("startDate", "2026-01-01").param("endDate", "2026-12-31"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(8));
    }

    /**
     * TC-009 — <b>LỆCH (B-09).</b> Hai tham số {@code startDate}/{@code endDate} là
     * BẮT BUỘC (thiếu thì 400) nhưng {@code AllocationService.getTimeline} không hề
     * dùng tới chúng — đỉnh tải luôn tính trên cửa sổ mặc định. Hệ quả: bộ lọc
     * khoảng thời gian trên màn timeline của RM không có tác dụng.
     *
     * <p>Test khẳng định hành vi HIỆN TẠI: hai khoảng thời gian khác hẳn nhau cho
     * ra kết quả y hệt. Khi ai đó sửa lỗi, test này sẽ đỏ — lúc đó đổi assert.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-009 | GET /allocations/timeline | LỆCH: đổi khoảng ngày không đổi kết quả (B-09)")
    void tc009_khoangNgayBiBoQua() throws Exception {
        phanBo(1, truoc(30), sau(30), "50");

        String ketQua2026 = mvc.perform(get(EP + "/timeline")
                        .param("startDate", "2026-01-01").param("endDate", "2026-12-31"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String ketQua1999 = mvc.perform(get(EP + "/timeline")
                        .param("startDate", "1999-01-01").param("endDate", "1999-01-02"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(ketQua1999)
                .as("tham số ngày đang bị bỏ qua — xem B-09 trong docs/BUGS_FROM_IT.md")
                .isEqualTo(ketQua2026);
    }

    /**
     * TC-010 — <b>LỆCH (B-02).</b> Nhân sự đã bị phân bổ 200% (hai dòng 100% trùng
     * thời gian) nhưng {@code remainingPercent} vẫn báo còn trống 100%, vì phép
     * tính tải chỉ đọc bảng task và bỏ qua hoàn toàn bảng allocation.
     *
     * <p>Đây chính là lý do module Conflict Management không bao giờ tự sinh
     * ConflictCase: cùng một hàm tính đỉnh tải được dùng cho cả hai chỗ.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | GET /allocations | LỆCH: phân bổ 200% vẫn báo còn trống 100% (B-02)")
    void tc010_phanBoKhongTinhVaoTai() throws Exception {
        phanBo(1, truoc(10), sau(60), "100");
        phanBo(1, truoc(10), sau(60), "100");

        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].allocationPercent").value(100))
           .andExpect(jsonPath("$[0].remainingPercent").value(100));
    }

    /** TC-011 — Thiếu tham số bắt buộc. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | GET /allocations/timeline | thiếu startDate/endDate → 400")
    void tc011_thieuThamSo() throws Exception {
        mvc.perform(get(EP + "/timeline")).andExpect(status().isBadRequest());
    }

    /** TC-012 — Security. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-012 | GET /allocations/timeline | sai role (DIRECTOR) → 403")
    void tc012_timelineSaiRole() throws Exception {
        mvc.perform(get(EP + "/timeline")
                        .param("startDate", "2026-01-01").param("endDate", "2026-12-31"))
           .andExpect(status().isForbidden());
    }

    // ── tra cứu dự án (dùng chung 3 vai trò) ────────────────────────────

    /** TC-013 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-013 | GET /projects | RM → 200 + 1 dự án")
    void tc013_traCuuDuAn() throws Exception {
        mvc.perform(get("/api/projects"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           // DTO rút gọn dùng tên trường id/name, KHÔNG phải projectId/projectName
           // như các DTO dự án khác — dễ nhầm khi viết FE.
           .andExpect(jsonPath("$[0].id").value(1))
           .andExpect(jsonPath("$[0].name").value("Test Project Alpha"));
    }

    /** TC-014 — Endpoint này mở rộng hơn phần còn lại của controller: PM cũng gọi được. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-014 | GET /projects | PM → 200 (ghi đè quyền cấp class)")
    void tc014_pmGoiDuoc() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isOk());
    }

    /** TC-015 — Director cũng nằm trong danh sách được phép. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-015 | GET /projects | Director → 200")
    void tc015_directorGoiDuoc() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isOk());
    }

    /** TC-016 — Security: TL không nằm trong danh sách. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-016 | GET /projects | sai role (TL) → 403")
    void tc016_tlKhongGoiDuoc() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isForbidden());
    }
}
