package com.g105.prms_backend.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.Allocation;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_ResourceInventoryController (Kho nguồn lực của RM).
 *
 * <p>Phân quyền không đều trong cùng một controller: quyền cấp class là RM, hai
 * endpoint đọc danh sách/chi tiết được ghi đè thêm DIRECTOR, còn
 * {@code /skills}, {@code /departments} và {@code PUT /{id}} thì không — nên
 * Director đọc được hồ sơ nguồn lực nhưng không lấy nổi danh mục kỹ năng để lọc
 * (TC-014). Ghi nhận theo đúng hành vi hiện tại.</p>
 *
 * <p>Hai mục lệch ghi trong {@code docs/BUGS_FROM_IT.md}: định dạng ngày sai ở
 * phần phân công (B-11, TC-012) và {@code PUT /{id}} không lưu gì (B-12, TC-016).</p>
 */
class ResourceInventoryControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/resources";

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private void phanBo(int staffId) {
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationPercent(new BigDecimal("50.00"))
                .startDate(LocalDate.of(2026, 3, 2))
                .endDate(LocalDate.of(2026, 10, 31))
                .status("ACTIVE")
                .deleted(false)
                .build());
    }

    // ── danh sách ───────────────────────────────────────────────────────

    /** TC-001 — Happy path: kho nguồn lực gồm toàn bộ nhân sự. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-001 | GET /resources | RM → 200 + 8 nhân sự")
    void tc001_danhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(8))
           .andExpect(jsonPath("$.content.length()").value(8));
    }

    /** TC-002 — Director xem read-only kho nguồn lực. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-002 | GET /resources | Director → 200 (ghi đè quyền cấp class)")
    void tc002_directorDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isOk());
    }

    /** TC-003 — Security. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | GET /resources | sai role (PM) → 403")
    void tc003_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-004 — NFR-SEC01. */
    @Test
    @DisplayName("TC-004 | GET /resources | không có phiên → 401")
    void tc004_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    /**
     * TC-005 — Phân trang: {@code totalElements} là tổng số bản ghi khớp bộ lọc
     * trên toàn bộ dữ liệu, không phải số phần tử của trang hiện tại.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-005 | GET /resources?size=3 | → 200 + 3 bản ghi nhưng totalElements = 8")
    void tc005_phanTrang() throws Exception {
        mvc.perform(get(EP).param("size", "3"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(3))
           .andExpect(jsonPath("$.totalElements").value(8));
    }

    /** TC-006 — Boundary: trang vượt quá dữ liệu thì trả rỗng chứ không lỗi. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-006 | GET /resources?page=99 | → 200 + content rỗng, không lỗi")
    void tc006_trangVuotQua() throws Exception {
        mvc.perform(get(EP).param("page", "99"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(0))
           .andExpect(jsonPath("$.totalElements").value(8));
    }

    /** TC-007 — Tìm theo tên. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-007 | GET /resources?search=director | → 200 + 1 kết quả")
    void tc007_timTheoTen() throws Exception {
        mvc.perform(get(EP).param("search", "director"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(1));
    }

    /** TC-008 — Tìm theo email cũng phải khớp. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-008 | GET /resources?search=staff02@ | tìm theo email → 200 + 1")
    void tc008_timTheoEmail() throws Exception {
        mvc.perform(get(EP).param("search", "staff02@"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(1));
    }

    /** TC-009 — Lọc theo phòng ban: BE_TEAM có staff_01, tl_01, staff_02. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-009 | GET /resources?department=Backend Team | → 200 + 3 người")
    void tc009_locTheoPhongBan() throws Exception {
        mvc.perform(get(EP).param("department", "Backend Team"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(3));
    }

    /**
     * TC-010 — Trạng thái được suy từ đỉnh tải: chưa có task nào nên tất cả đều
     * "available" và còn trống 100%.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-010 | GET /resources?status=available | → 200 + cả 8 người đều rảnh")
    void tc010_locTheoTrangThai() throws Exception {
        mvc.perform(get(EP).param("status", "available"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(8))
           .andExpect(jsonPath("$.content[0].remainingPercent").value(100));
    }

    /** TC-011 — Lọc theo kỹ năng: nhân sự trong seed chưa gắn kỹ năng nào. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-011 | GET /resources?skill=Java | seed chưa gắn kỹ năng → 200 + 0")
    void tc011_locTheoKyNang() throws Exception {
        mvc.perform(get(EP).param("skill", "Java"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalElements").value(0));
    }

    // ── chi tiết ────────────────────────────────────────────────────────

    /** TC-012 — Happy path. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-012 | GET /resources/1 | → 200 + hồ sơ nguồn lực")
    void tc012_chiTiet() throws Exception {
        mvc.perform(get(EP + "/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value(1))
           .andExpect(jsonPath("$.name").value("Test Staff 01"))
           .andExpect(jsonPath("$.department").value("Backend Team"))
           .andExpect(jsonPath("$.level").value("Junior"))
           .andExpect(jsonPath("$.status").value("available"));
    }

    /**
     * TC-013 — <b>LỆCH (B-11).</b> Ngày trong danh sách phân công bị định dạng sai:
     * {@code DateTimeFormatter.ofPattern("yyyy-MM-DD")} dùng {@code DD} là
     * <b>ngày thứ mấy trong NĂM</b>, không phải ngày trong tháng.
     *
     * <p>Phân bổ thật chạy 02/03/2026 → 31/10/2026, nhưng API trả về
     * {@code "2026-03-61"} và {@code "2026-10-304"} (61 và 304 là số thứ tự ngày
     * trong năm). Test khẳng định hành vi HIỆN TẠI; sửa xong sẽ đỏ, lúc đó đổi
     * assert về "2026-03-02" / "2026-10-31".
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-013 | GET /resources/1 | LỆCH: ngày phân công ra sai định dạng (B-11)")
    void tc013_ngayPhanCongSaiDinhDang() throws Exception {
        phanBo(1);

        mvc.perform(get(EP + "/1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.currentAssignments.length()").value(1))
           .andExpect(jsonPath("$.currentAssignments[0].startDate").value("2026-03-61"))
           .andExpect(jsonPath("$.currentAssignments[0].endDate").value("2026-10-304"));
    }

    /** TC-014 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-014 | GET /resources/9999 | không tồn tại → 404")
    void tc014_khongTonTai() throws Exception {
        mvc.perform(get(EP + "/9999"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy nhân sự"));
    }

    // ── cập nhật ────────────────────────────────────────────────────────

    /**
     * TC-015 — <b>LỆCH (B-12).</b> Endpoint nhận đủ level/department/skills/note
     * và trả 200, nhưng {@code updateResource()} chỉ đặt lại {@code updatedAt} rồi
     * lưu — KHÔNG ghi bất kỳ trường nào trong request. Người dùng sửa xong thấy
     * báo thành công mà dữ liệu không đổi.
     */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-015 | PUT /resources/1 | LỆCH: trả 200 nhưng không lưu gì (B-12)")
    void tc015_capNhatKhongLuuGi() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"level":"Senior","department":"Frontend Team",
                                  "skills":["Java"],"note":"Ghi chu moi"}
                                 """))
           .andExpect(status().isOk());

        mvc.perform(get(EP + "/1"))
           .andExpect(jsonPath("$.level").value("Junior"))
           .andExpect(jsonPath("$.department").value("Backend Team"))
           .andExpect(jsonPath("$.note").doesNotExist());
    }

    /** TC-016 — Input Validation vẫn có tác dụng dù dữ liệu không được lưu. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-016 | PUT /resources/1 | level rỗng → 400")
    void tc016_thieuLevel() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":\"\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.level").value("Level không được để trống"));
    }

    /** TC-017 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-017 | PUT /resources/9999 | không tồn tại → 404")
    void tc017_capNhatKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":\"Senior\"}"))
           .andExpect(status().isNotFound());
    }

    /** TC-018 — Security: Director đọc được nhưng không sửa được. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-018 | PUT /resources/1 | Director → 403 (chỉ RM được sửa)")
    void tc018_directorKhongSuaDuoc() throws Exception {
        mvc.perform(put(EP + "/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":\"Senior\"}"))
           .andExpect(status().isForbidden());
    }

    // ── danh mục phục vụ bộ lọc ─────────────────────────────────────────

    /** TC-019 — Danh mục kỹ năng đang hoạt động, dùng đổ dropdown bộ lọc. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-019 | GET /resources/skills | → 200 + 2 kỹ năng đang bật")
    void tc019_danhMucKyNang() throws Exception {
        mvc.perform(get(EP + "/skills"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-020 — Danh mục phòng ban. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-020 | GET /resources/departments | → 200 + Backend Team")
    void tc020_danhMucPhongBan() throws Exception {
        mvc.perform(get(EP + "/departments"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0]").value("Backend Team"));
    }

    /**
     * TC-021 — Phân quyền không đều: Director đọc được danh sách nguồn lực
     * (TC-002) nhưng KHÔNG lấy được danh mục kỹ năng để lọc, vì hai endpoint
     * danh mục không ghi đè quyền cấp class. Ghi nhận hành vi hiện tại.
     */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-021 | GET /resources/skills | Director → 403 dù đọc được danh sách")
    void tc021_directorKhongLayDuocDanhMuc() throws Exception {
        mvc.perform(get(EP + "/skills")).andExpect(status().isForbidden());
    }
}
