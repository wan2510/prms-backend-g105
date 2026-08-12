package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.g105.prms_backend.model.entity.AllocationRequest;
import com.g105.prms_backend.repository.AllocationRequestRepository;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;

/**
 * L2 — sheet TC_AllocationRequestController (SCR-47/48/49 — Allocation Request).
 *
 * <p>Vòng đời một yêu cầu nguồn lực, trải trên 2 vai trò:</p>
 * <pre>
 *   PM tạo                     → SUBMITTED
 *   TL gửi ứng viên            → REVIEWED     (CHƯA sinh allocation)
 *   PM duyệt                   → ALLOCATED    (LÚC NÀY mới sinh allocation)
 *   PM từ chối                 → SUBMITTED    (trả về hàng đợi, xoá ứng viên)
 *   TL báo không xếp được người → CONFLICTED
 *   PM huỷ                     → CANCELLED
 * </pre>
 *
 * <p>Seed: pm_01 sở hữu dự án 1; tl_01 phụ trách BE_TEAM có staff_01 và staff_02
 * là nhân sự role STAFF. Dự án 1 không có start/end date nên luật "khoảng thời
 * gian yêu cầu phải nằm trong timeline dự án" không kích hoạt.</p>
 *
 * <p>Điểm đáng giá nhất: TC-018 chứng minh allocation CHỈ sinh ở bước PM duyệt,
 * không sinh sớm ở bước TL gửi ứng viên — nếu sai, nhân sự bị giữ chỗ trước khi
 * có ai đồng ý.</p>
 */
class AllocationRequestControllerIT extends BaseIntegrationTest {

    private static final String PM = "/api/pm/allocation-requests";
    private static final String TL = "/api/tl/allocation-requests";

    @Autowired
    private AllocationRequestRepository reqRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String taoYeuCau() {
        return """
               {"projectId":1,"assignedTlStaffId":2,"jobPositionId":1,"jobLevelId":1,
                "skillIds":[1],"quantity":1,"plannedHours":80,
                "startDate":"2026-09-01","endDate":"2026-10-31","requestNote":"Can 1 dev"}
               """;
    }

    private String chonUngVien(int staffId) {
        return "{\"candidateStaffId\":" + staffId + ",\"note\":\"Ung vien phu hop\"}";
    }

    /** Dựng thẳng một yêu cầu ở trạng thái mong muốn để không phải diễn lại cả luồng. */
    private Long yeuCau(String status, Integer ungVienStaffId) {
        AllocationRequest ar = AllocationRequest.builder()
                .project(projectRepo.findById(1L).orElseThrow())
                .requestedByPm(staffRepo.findById(3).orElseThrow())
                .reviewedByTl(staffRepo.findById(2).orElseThrow())
                .requestedStaff(ungVienStaffId == null ? null
                        : staffRepo.findById(ungVienStaffId).orElseThrow())
                .quantity(1)
                .effortPercent(new java.math.BigDecimal("25.00"))
                .startDate(LocalDate.of(2026, 9, 1))
                .endDate(LocalDate.of(2026, 10, 31))
                .status(status)
                .deleted(false)
                .build();
        return reqRepo.save(ar).getId();
    }

    // ══ SCR-49: PM tạo yêu cầu ═════════════════════════════════════════

    /**
     * TC-001 — Happy path. %effort KHÔNG do người dùng nhập mà được quy đổi từ số
     * giờ kế hoạch, y hệt công thức dùng cho task.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | POST /pm/allocation-requests | hợp lệ → SUBMITTED + %effort quy từ giờ")
    void tc001_taoYeuCau() throws Exception {
        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON).content(taoYeuCau()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SUBMITTED"))
           .andExpect(jsonPath("$.assignedTlStaffId").value(2))
           .andExpect(jsonPath("$.effortPercent").isNotEmpty());

        assertThat(reqRepo.count()).isEqualTo(1);
    }

    /**
     * TC-002 — Một dòng nhu cầu cần N người được TÁCH thành N yêu cầu riêng, mỗi
     * yêu cầu 1 người, để TL gán từng người và PM duyệt từng người.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | POST /pm/allocation-requests | quantity=3 → tách thành 3 yêu cầu")
    void tc002_tachTheoSoLuong() throws Exception {
        String body = taoYeuCau().replace("\"quantity\":1", "\"quantity\":3");

        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isOk());

        assertThat(reqRepo.count()).as("3 người = 3 yêu cầu riêng").isEqualTo(3);
    }

    /** TC-003 — Input Validation. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-003 | POST /pm/allocation-requests | thiếu plannedHours → 400")
    void tc003_thieuSoGio() throws Exception {
        String body = taoYeuCau().replace("\"plannedHours\":80,", "");

        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.plannedHours").value("Số giờ kế hoạch là bắt buộc"));
    }

    /** TC-004 — Lỗi nghiệp vụ: khoảng ngày ngược. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-004 | POST /pm/allocation-requests | endDate < startDate → 400")
    void tc004_ngayNguoc() throws Exception {
        String body = taoYeuCau().replace("\"endDate\":\"2026-10-31\"", "\"endDate\":\"2026-08-01\"");

        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ngày kết thúc phải >= ngày bắt đầu"));
    }

    /** TC-005 — Phạm vi dữ liệu: PM khác không tạo yêu cầu cho dự án này. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-005 | POST /pm/allocation-requests | dự án của PM khác → 403")
    void tc005_duAnNguoiKhac() throws Exception {
        Long id = projectRepo.save(com.g105.prms_backend.model.entity.Project.builder()
                .projectName("Du An Cua Nguoi Khac")
                .ownerPm(staffRepo.findById(4).orElseThrow())
                .status("ACTIVE").deleted(false).build()).getProjectId();

        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON)
                        .content(taoYeuCau().replace("\"projectId\":1", "\"projectId\":" + id)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn không phải PM phụ trách dự án này"));
    }

    /** TC-006 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-006 | POST /pm/allocation-requests | sai role (TL) → 403")
    void tc006_saiRoleTao() throws Exception {
        mvc.perform(post(PM).contentType(MediaType.APPLICATION_JSON).content(taoYeuCau()))
           .andExpect(status().isForbidden());
    }

    /** TC-007 — NFR-SEC01. */
    @Test
    @DisplayName("TC-007 | GET /pm/allocation-requests | không có phiên → 401")
    void tc007_chuaDangNhap() throws Exception {
        mvc.perform(get(PM)).andExpect(status().isUnauthorized());
    }

    /** TC-008 — Danh sách TL để PM chọn người phụ trách, kèm sĩ số team. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | GET /pm/allocation-requests/team-leads | → 200 + tl_01 có 2 nhân sự")
    void tc008_danhSachTl() throws Exception {
        mvc.perform(get(PM + "/team-leads"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(2))
           .andExpect(jsonPath("$[0].staffCount").value(2));
    }

    /** TC-009 — PM chỉ thấy yêu cầu do chính mình tạo. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | GET /pm/allocation-requests | → 200 + yêu cầu của chính mình")
    void tc009_danhSachCuaToi() throws Exception {
        yeuCau("SUBMITTED", null);

        mvc.perform(get(PM))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    // ══ PM sửa / huỷ ═══════════════════════════════════════════════════

    /** TC-010 — Happy path: sửa được khi TL chưa xử lý. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-010 | PUT /pm/allocation-requests/{id} | đang SUBMITTED → 200")
    void tc010_suaKhiChuaXuLy() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(put(PM + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assignedTlStaffId":2,"jobPositionId":1,"jobLevelId":2,
                                  "skillIds":[1,2],"plannedHours":120,
                                  "startDate":"2026-09-01","endDate":"2026-11-30",
                                  "requestNote":"Da sua"}
                                 """))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.requestNote").value("Da sua"))
           .andExpect(jsonPath("$.jobLevelId").value(2));
    }

    /**
     * TC-011 — Khoá sửa từ REVIEWED trở đi: TL đã chọn người dựa trên đúng bộ tiêu
     * chí cũ, đổi ngầm phía dưới sẽ làm quyết định của TL thành sai.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-011 | PUT /pm/allocation-requests/{id} | đang REVIEWED → 409 (khoá sửa)")
    void tc011_khongSuaKhiTlDaGui() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(put(PM + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                 {"assignedTlStaffId":2,"plannedHours":120,
                                  "startDate":"2026-09-01","endDate":"2026-11-30"}
                                 """))
           .andExpect(status().isConflict());
    }

    /** TC-012 — Happy path: huỷ yêu cầu đang mở. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-012 | POST /pm/allocation-requests/{id}/cancel | → 200 + CANCELLED")
    void tc012_huy() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(PM + "/" + id + "/cancel"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    /** TC-013 — Huỷ hai lần. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-013 | POST /cancel | yêu cầu đã CANCELLED → 409")
    void tc013_huyHaiLan() throws Exception {
        Long id = yeuCau("CANCELLED", null);

        mvc.perform(post(PM + "/" + id + "/cancel"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ huỷ được yêu cầu đang mở (chưa phân bổ / chưa huỷ)"));
    }

    // ══ SCR-48: TL xử lý ═══════════════════════════════════════════════

    /** TC-014 — Hộp thư của TL: chỉ yêu cầu PM chỉ định cho chính mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-014 | GET /tl/allocation-requests | → 200 + yêu cầu được giao")
    void tc014_hopThuTl() throws Exception {
        yeuCau("SUBMITTED", null);

        mvc.perform(get(TL))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-015 — Danh sách ứng viên trong team kèm tải hiện tại. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-015 | GET /tl/allocation-requests/{id}/candidates | → 200 + 2 nhân sự STAFF")
    void tc015_ungVienTrongTeam() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(get(TL + "/" + id + "/candidates"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /**
     * TC-016 — Happy path quan trọng: TL gửi ứng viên thì yêu cầu sang REVIEWED
     * nhưng KHÔNG được sinh allocation. Giữ chỗ trước khi PM đồng ý là sai luồng.
     */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-016 | POST /tl/.../confirm | → 200 + REVIEWED + CHƯA sinh allocation")
    void tc016_tlGuiUngVien() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(TL + "/" + id + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(1)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("REVIEWED"))
           .andExpect(jsonPath("$.requestedStaffId").value(1));

        assertThat(assignmentRepo.count())
                .as("allocation chỉ được sinh khi PM duyệt, không phải khi TL gửi")
                .isZero();
    }

    /** TC-017 — Ứng viên phải là nhân sự role STAFF trong team của TL. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-017 | POST /confirm | ứng viên ngoài team (pm_01) → 403")
    void tc017_ungVienNgoaiTeam() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(TL + "/" + id + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(3)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message")
                   .value("Ứng viên phải là nhân viên (role STAFF) thuộc team bạn phụ trách"));
    }

    /** TC-018 — Chính TL cũng không được tự đề xuất mình (chỉ role STAFF). */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-018 | POST /confirm | TL tự đề xuất chính mình → 403")
    void tc018_tlTuDeXuatMinh() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(TL + "/" + id + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(2)))
           .andExpect(status().isForbidden());
    }

    /** TC-019 — Input Validation. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-019 | POST /confirm | thiếu candidateStaffId → 400")
    void tc019_thieuUngVien() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(TL + "/" + id + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.candidateStaffId").value("Cần chọn ứng viên"));
    }

    /** TC-020 — Chuyển trạng thái sai: gửi ứng viên cho yêu cầu đã duyệt. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-020 | POST /confirm | yêu cầu đã ALLOCATED → 409")
    void tc020_guiChoYeuCauDaDuyet() throws Exception {
        Long id = yeuCau("ALLOCATED", 1);

        mvc.perform(post(TL + "/" + id + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(1)))
           .andExpect(status().isConflict());
    }

    /** TC-021 — TL đổi lại ứng viên khi PM chưa quyết. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-021 | PUT /tl/.../candidate | đang REVIEWED → 200 + đổi người")
    void tc021_doiUngVien() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(put(TL + "/" + id + "/candidate").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(8)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("REVIEWED"))
           .andExpect(jsonPath("$.requestedStaffId").value(8));
    }

    /** TC-022 — Đổi sang chính người đang có là thao tác vô nghĩa. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-022 | PUT /candidate | trùng ứng viên hiện tại → 400")
    void tc022_doiTrungNguoiCu() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(put(TL + "/" + id + "/candidate").contentType(MediaType.APPLICATION_JSON)
                        .content(chonUngVien(1)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Ứng viên mới trùng với ứng viên đã gửi"));
    }

    /** TC-023 — TL báo không xếp được người. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-023 | POST /tl/.../raise-conflict | → 200 + CONFLICTED")
    void tc023_baoXungDot() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(TL + "/" + id + "/raise-conflict").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Team het nguoi trong khoang nay\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CONFLICTED"));
    }

    /** TC-024 — Security: PM không dùng được endpoint của TL. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-024 | GET /tl/allocation-requests | sai role (PM) → 403")
    void tc024_pmKhongVaoDuocHopThuTl() throws Exception {
        mvc.perform(get(TL)).andExpect(status().isForbidden());
    }

    // ══ PM duyệt / từ chối ═════════════════════════════════════════════

    /**
     * TC-025 — Happy path trọng tâm: PM duyệt thì yêu cầu sang ALLOCATED VÀ một
     * dòng allocation CONFIRMED được sinh ra cho đúng ứng viên.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-025 | POST /pm/.../approve | → 200 + ALLOCATED + sinh allocation CONFIRMED")
    void tc025_pmDuyet() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + id + "/approve"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ALLOCATED"));

        var phanBo = assignmentRepo.findAllByStaffOrderByStartDateDesc(1);
        assertThat(phanBo).hasSize(1);
        assertThat(phanBo.get(0).getStatus()).isEqualTo("CONFIRMED");
        assertThat(phanBo.get(0).getProject().getProjectId()).isEqualTo(1L);
    }

    /** TC-026 — Chuyển trạng thái sai: duyệt khi TL chưa gửi ứng viên. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-026 | POST /approve | đang SUBMITTED → 409 + không sinh allocation")
    void tc026_duyetKhiChuaCoUngVien() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(PM + "/" + id + "/approve"))
           .andExpect(status().isConflict());

        assertThat(assignmentRepo.count()).isZero();
    }

    /** TC-027 — Duyệt hai lần. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-027 | POST /approve | duyệt lần 2 → 409")
    void tc027_duyetHaiLan() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + id + "/approve")).andExpect(status().isOk());
        mvc.perform(post(PM + "/" + id + "/approve")).andExpect(status().isConflict());
    }

    /**
     * TC-028 — Chặn phân bổ trùng: cùng người, cùng dự án, trùng khoảng thời gian.
     * Duyệt yêu cầu thứ hai phải bị từ chối.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-028 | POST /approve | ứng viên đã có phân bổ trùng thời gian → 409")
    void tc028_phanBoTrung() throws Exception {
        Long dau = yeuCau("REVIEWED", 1);
        Long sau = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + dau + "/approve")).andExpect(status().isOk());

        mvc.perform(post(PM + "/" + sau + "/approve"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Test Staff 01 đã có phân bổ trùng thời gian trong dự án này."));
    }

    /**
     * TC-029 — PM từ chối: yêu cầu quay về hàng đợi (SUBMITTED), ứng viên bị xoá
     * để TL chọn lại, và lý do được ghi vào reviewNote.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-029 | POST /pm/.../reject | → 200 + về SUBMITTED + xoá ứng viên + ghi lý do")
    void tc029_pmTuChoi() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + id + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Chua du kinh nghiem\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SUBMITTED"))
           .andExpect(jsonPath("$.requestedStaffId").doesNotExist())
           .andExpect(jsonPath("$.reviewNote").value("PM từ chối Test Staff 01: Chua du kinh nghiem"));

        assertThat(assignmentRepo.count()).isZero();
    }

    /** TC-030 — Không nêu lý do thì hệ thống điền lý do mặc định (body không bắt buộc). */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-030 | POST /reject | không có body → 200 + lý do mặc định")
    void tc030_tuChoiKhongLyDo() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + id + "/reject"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reviewNote")
                   .value("PM từ chối Test Staff 01: PM không chấp nhận ứng viên này"));
    }

    /** TC-031 — Chuyển trạng thái sai. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-031 | POST /reject | đang SUBMITTED (chưa có ứng viên) → 409")
    void tc031_tuChoiSaiTrangThai() throws Exception {
        Long id = yeuCau("SUBMITTED", null);

        mvc.perform(post(PM + "/" + id + "/reject"))
           .andExpect(status().isConflict());
    }

    /** TC-032 — PM xem tải của ứng viên trước khi quyết định. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-032 | GET /pm/.../candidates | → 200 + tải của ứng viên TL gửi")
    void tc032_xemTaiUngVien() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(get(PM + "/" + id + "/candidates"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /** TC-033 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-033 | POST /pm/allocation-requests/9999/approve | không tồn tại → 404")
    void tc033_khongTonTai() throws Exception {
        mvc.perform(post(PM + "/9999/approve")).andExpect(status().isNotFound());
    }

    /** TC-034 — Security. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-034 | POST /pm/.../approve | sai role (RM) → 403")
    void tc034_saiRoleDuyet() throws Exception {
        Long id = yeuCau("REVIEWED", 1);

        mvc.perform(post(PM + "/" + id + "/approve")).andExpect(status().isForbidden());
    }
}
