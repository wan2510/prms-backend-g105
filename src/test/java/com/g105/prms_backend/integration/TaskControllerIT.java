package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

/**
 * L2 — sheet TC_TaskController (BF-03/FT-23, SCR-28 Task List, SCR-30 Task Assigning).
 *
 * <p>Điều kiện gán người quan trọng nhất của module này: PM CHỈ giao được task cho
 * nhân sự có allocation {@code CONFIRMED/ACTIVE} sinh ra từ một allocation request
 * ĐÃ ĐƯỢC DUYỆT ({@code allocation_request_id IS NOT NULL}). Allocation nhập tay
 * không đi qua luồng duyệt sẽ bị loại — {@link #tc008_phanBoNhapTayKhongTinh()}
 * kiểm đúng chỗ này, và đây là loại luật chỉ integration test bắt được vì nó nằm
 * trong câu truy vấn chứ không nằm trong code Java.</p>
 *
 * <p>Ngày dùng trong test cố định (2026-03-02 → 2026-03-31) thay vì
 * {@code LocalDate.now()}, để kết quả không đổi theo ngày chạy test.</p>
 */
class TaskControllerIT extends BaseIntegrationTest {

    private static final String EP = "/api/pm/tasks";
    private static final String BAT_DAU = "2026-03-02";
    private static final String HAN = "2026-03-31";

    @Autowired
    private TaskRepository taskRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    private String taskBody(long projectId, String title, String batDau, String han, String gio) {
        return """
               {"projectId":%d,"title":"%s","description":"Mo ta",
                "startDate":"%s","dueDate":"%s","plannedHours":%s}
               """.formatted(projectId, title, batDau, han, gio);
    }

    /**
     * Phân bổ đủ điều kiện nhận task: đi qua luồng duyệt (có allocationRequestId)
     * và đang ở trạng thái ACTIVE.
     */
    private void phanBoDaDuyet(int staffId) {
        luuPhanBo(staffId, 1L, "ACTIVE");
    }

    private void luuPhanBo(int staffId, Long allocationRequestId, String status) {
        assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(staffId).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationRequestId(allocationRequestId)
                .allocationPercent(new BigDecimal("50.00"))
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .status(status)
                .deleted(false)
                .build());
    }

    /** Dự án của rm_01 (staff_id=4). */
    private Long duAnCuaNguoiKhac() {
        return projectRepo.save(Project.builder()
                .projectName("Du An Cua Nguoi Khac")
                .ownerPm(staffRepo.findById(4).orElseThrow())
                .status("ACTIVE").deleted(false).build()).getProjectId();
    }

    /** Tạo 1 task của dự án 1 (chưa gán ai) và trả về id. */
    private Long taoTask() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task mau", BAT_DAU, HAN, "40")))
           .andExpect(status().isCreated());
        return taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(1L)
                .get(0).getTaskId();
    }

    // ── SCR-28: danh sách ───────────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-001 | GET /pm/tasks | PM → 200 + [] (seed chưa có task)")
    void tc001_danhSach() throws Exception {
        mvc.perform(get(EP))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-002 — Happy path: lọc theo dự án. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-002 | GET /pm/tasks?projectId=1 | → 200 + 1 task vừa tạo")
    void tc002_locTheoDuAn() throws Exception {
        taoTask();

        mvc.perform(get(EP).param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].title").value("Task mau"));
    }

    /** TC-003 — SCR-28: Director xem read-only toàn bộ task. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-003 | GET /pm/tasks | Director → 200 (read-only toàn bộ)")
    void tc003_directorDocDuoc() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isOk());
    }

    /** TC-004 — Security. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-004 | GET /pm/tasks | sai role (TL) → 403")
    void tc004_saiRole() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isForbidden());
    }

    /** TC-005 — NFR-SEC01. */
    @Test
    @DisplayName("TC-005 | GET /pm/tasks | không có phiên → 401")
    void tc005_chuaDangNhap() throws Exception {
        mvc.perform(get(EP)).andExpect(status().isUnauthorized());
    }

    // ── SCR-30: danh sách nhân sự được giao task ────────────────────────

    /** TC-006 — Chưa có phân bổ nào thì không giao được cho ai. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-006 | GET /pm/tasks/assignable-staff | chưa có phân bổ → 200 + []")
    void tc006_chuaCoAiDuocGiao() throws Exception {
        mvc.perform(get(EP + "/assignable-staff").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-007 — Happy path: phân bổ ACTIVE từ request đã duyệt thì hiện ra. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-007 | GET /pm/tasks/assignable-staff | có phân bổ đã duyệt → 200 + 1 người")
    void tc007_coNguoiDuocGiao() throws Exception {
        phanBoDaDuyet(1);

        mvc.perform(get(EP + "/assignable-staff").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].staffId").value(1));
    }

    /**
     * TC-008 — Luật lọc nằm trong câu truy vấn: phân bổ KHÔNG gắn allocation
     * request (dữ liệu nhập tay / dữ liệu cũ) thì không được tính, dù trạng thái
     * vẫn ACTIVE. Đây là chỗ dễ vỡ nhất khi ai đó sửa query mà không biết vì sao
     * có điều kiện đó.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-008 | GET /pm/tasks/assignable-staff | phân bổ nhập tay (không qua duyệt) → vẫn []")
    void tc008_phanBoNhapTayKhongTinh() throws Exception {
        luuPhanBo(1, null, "ACTIVE");

        mvc.perform(get(EP + "/assignable-staff").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-009 — Phân bổ đã kết thúc (COMPLETED) cũng bị loại. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-009 | GET /pm/tasks/assignable-staff | phân bổ COMPLETED → vẫn []")
    void tc009_phanBoDaKetThuc() throws Exception {
        luuPhanBo(1, 1L, "COMPLETED");

        mvc.perform(get(EP + "/assignable-staff").param("projectId", "1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-010 — Thiếu tham số bắt buộc. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-010 | GET /pm/tasks/assignable-staff | thiếu projectId → 400")
    void tc010_thieuProjectId() throws Exception {
        mvc.perform(get(EP + "/assignable-staff")).andExpect(status().isBadRequest());
    }

    /** TC-011 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-011 | GET /pm/tasks/assignable-staff | dự án của PM khác → 403")
    void tc011_duAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(get(EP + "/assignable-staff").param("projectId", String.valueOf(id)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Bạn không phải PM của dự án này"));
    }

    // ── tạo task ────────────────────────────────────────────────────────

    /**
     * TC-012 — Happy path. Task mới luôn ở PENDING và {@code effortPercent} được
     * TÍNH LẠI mỗi lần trả về từ giờ + khoảng ngày, không lưu trong DB.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-012 | POST /pm/tasks | hợp lệ → 201 + status PENDING + effortPercent tính ra")
    void tc012_taoTask() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Viet API bao cao", BAT_DAU, HAN, "40")))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.title").value("Viet API bao cao"))
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.assignedStaffId").doesNotExist())
           .andExpect(jsonPath("$.effortPercent").isNotEmpty());

        assertThat(taskRepo.count()).isEqualTo(1);
    }

    /** TC-013 — Input Validation. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-013 | POST /pm/tasks | tiêu đề rỗng → 400")
    void tc013_thieuTieuDe() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "", BAT_DAU, HAN, "40")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.title").value("Tiêu đề task là bắt buộc"));
    }

    /** TC-014 — Boundary: số giờ phải lớn hơn 0. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-014 | POST /pm/tasks | plannedHours = 0 → 400")
    void tc014_soGioBangKhong() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task", BAT_DAU, HAN, "0")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.plannedHours").value("Số giờ kế hoạch phải lớn hơn 0"));
    }

    /** TC-015 — Lỗi nghiệp vụ: hạn sớm hơn ngày bắt đầu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-015 | POST /pm/tasks | dueDate < startDate → 400")
    void tc015_hanNguoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task", HAN, BAT_DAU, "40")))
           .andExpect(status().isBadRequest());
    }

    /**
     * TC-016 — 07 và 08/03/2026 là thứ Bảy và Chủ nhật. Khoảng không có ngày công
     * nào phải bị chặn: nếu để lọt, mẫu số tính effort bằng 0 và task biến mất khỏi
     * mọi phép tính tải.
     *
     * <p>Cố ý dùng cuối tuần chứ KHÔNG dùng ngày lễ: {@code WorkingDayService} chỉ
     * loại thứ Bảy/Chủ nhật, chưa trừ ngày nghỉ lễ (hạn chế đã ghi rõ trong javadoc
     * của lớp đó). Test đầu tiên tôi viết dùng 01/05 — lễ 30/4-1/5 — và nó trả 201,
     * đúng như hạn chế đó mô tả. Xem ghi chú về cấu hình chết ở báo cáo kèm theo.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-016 | POST /pm/tasks | khoảng chỉ có cuối tuần → 400")
    void tc016_khongCoNgayCong() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task", "2026-03-07", "2026-03-08", "8")))
           .andExpect(status().isBadRequest());
    }

    /** TC-017 — Lỗi nghiệp vụ: số giờ vượt sức một người trong khoảng đã chọn. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-017 | POST /pm/tasks | 100 giờ trong 1 ngày công → 400")
    void tc017_vuotSucNguoi() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task", "2026-03-02", "2026-03-02", "100")))
           .andExpect(status().isBadRequest());
    }

    /** TC-018 — Lỗi nghiệp vụ: trạng thái ngoài bộ giá trị DB cho phép. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-018 | POST /pm/tasks | status=DOING → 400")
    void tc018_statusKhongHopLe() throws Exception {
        String body = taskBody(1, "Task", BAT_DAU, HAN, "40")
                .replace("\"description\":\"Mo ta\"", "\"status\":\"DOING\"");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isBadRequest());
    }

    /**
     * TC-019 — SCR-30: giao task cho người CHƯA có phân bổ chính thức → 409.
     * Đây là chốt chặn tránh PM giao việc cho người mà TL chưa đề xuất/PM chưa duyệt.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | POST /pm/tasks | gán người chưa có phân bổ → 409")
    void tc019_ganNguoiChuaPhanBo() throws Exception {
        String body = taskBody(1, "Task", BAT_DAU, HAN, "40")
                .replace("\"description\":\"Mo ta\"", "\"assignedStaffId\":1");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isConflict());
    }

    /** TC-020 — Happy path: gán cho người đã có phân bổ hợp lệ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-020 | POST /pm/tasks | gán người đã có phân bổ → 201 + assignedStaffId=1")
    void tc020_ganNguoiHopLe() throws Exception {
        phanBoDaDuyet(1);
        String body = taskBody(1, "Task", BAT_DAU, HAN, "40")
                .replace("\"description\":\"Mo ta\"", "\"assignedStaffId\":1");

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.assignedStaffId").value(1))
           .andExpect(jsonPath("$.assignedStaffName").value("Test Staff 01"));
    }

    /** TC-021 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-021 | POST /pm/tasks | vào dự án của PM khác → 403")
    void tc021_taoVaoDuAnNguoiKhac() throws Exception {
        Long id = duAnCuaNguoiKhac();

        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(id, "Task", BAT_DAU, HAN, "40")))
           .andExpect(status().isForbidden());
    }

    /** TC-022 — Security: Director đọc được nhưng không tạo được. */
    @Test
    @WithMockUser(username = "director_01", roles = "DIRECTOR")
    @DisplayName("TC-022 | POST /pm/tasks | Director → 403 (read-only)")
    void tc022_directorKhongTaoDuoc() throws Exception {
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON)
                        .content(taskBody(1, "Task", BAT_DAU, HAN, "40")))
           .andExpect(status().isForbidden());
    }

    // ── cập nhật ────────────────────────────────────────────────────────

    /** TC-023 — Happy path. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-023 | PUT /pm/tasks/{id} | đổi tiêu đề → 200 + DB đổi")
    void tc023_capNhat() throws Exception {
        Long id = taoTask();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Task da sua\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.title").value("Task da sua"));

        assertThat(taskRepo.findById(id).orElseThrow().getTitle()).isEqualTo("Task da sua");
    }

    /**
     * TC-024 — SCR-30, cặp đôi với TC-025. Body KHÔNG chứa {@code assignedStaffId}
     * thì người được giao phải GIỮ NGUYÊN — cờ {@code assignedStaffIdPresent} chỉ
     * bật khi Jackson gọi setter, tức khi field thực sự có mặt trong JSON.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-024 | PUT /pm/tasks/{id} | body KHÔNG có assignedStaffId → giữ nguyên người cũ")
    void tc024_khongGuiThiGiuNguyen() throws Exception {
        phanBoDaDuyet(1);
        String body = taskBody(1, "Task", BAT_DAU, HAN, "40")
                .replace("\"description\":\"Mo ta\"", "\"assignedStaffId\":1");
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isCreated());
        Long id = taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(1L)
                .get(0).getTaskId();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Chi doi tieu de\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.assignedStaffId").value(1));
    }

    /** TC-025 — SCR-30: gửi {@code assignedStaffId: null} TƯỜNG MINH = gỡ người được giao. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-025 | PUT /pm/tasks/{id} | assignedStaffId = null tường minh → gỡ người được giao")
    void tc025_guiNullThiGoNguoi() throws Exception {
        phanBoDaDuyet(1);
        String body = taskBody(1, "Task", BAT_DAU, HAN, "40")
                .replace("\"description\":\"Mo ta\"", "\"assignedStaffId\":1");
        mvc.perform(post(EP).contentType(MediaType.APPLICATION_JSON).content(body))
           .andExpect(status().isCreated());
        Long id = taskRepo.findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(1L)
                .get(0).getTaskId();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedStaffId\":null}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.assignedStaffId").doesNotExist());

        assertThat(taskRepo.findById(id).orElseThrow().getAssignedStaff()).isNull();
    }

    /**
     * TC-026 — Kiểm tra chạy trên GIÁ TRỊ SAU KHI SỬA: chỉ rút ngắn hạn hoàn thành
     * mà giữ nguyên số giờ cũng có thể đẩy task vượt trần.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-026 | PUT /pm/tasks/{id} | rút hạn còn 1 ngày, giữ 40 giờ → 400")
    void tc026_rutHanThiVuotTran() throws Exception {
        Long id = taoTask();

        mvc.perform(put(EP + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"2026-03-02\"}"))
           .andExpect(status().isBadRequest());
    }

    /** TC-027 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-027 | PUT /pm/tasks/9999 | không tồn tại → 404")
    void tc027_capNhatKhongTonTai() throws Exception {
        mvc.perform(put(EP + "/9999").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\"}"))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.message").value("Không tìm thấy task"));
    }

    // ── xoá mềm ─────────────────────────────────────────────────────────

    /** TC-028 — Happy path: xoá mềm. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-028 | DELETE /pm/tasks/{id} | → 204 + xoá MỀM + biến khỏi danh sách")
    void tc028_xoaMem() throws Exception {
        Long id = taoTask();

        mvc.perform(delete(EP + "/" + id)).andExpect(status().isNoContent());

        assertThat(taskRepo.findById(id).orElseThrow().isDeleted()).isTrue();
        mvc.perform(get(EP).param("projectId", "1"))
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-029 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-029 | DELETE /pm/tasks/9999 | không tồn tại → 404")
    void tc029_xoaKhongTonTai() throws Exception {
        mvc.perform(delete(EP + "/9999")).andExpect(status().isNotFound());
    }

    // ── đồng bộ Azure (chưa cấu hình trong môi trường test) ─────────────

    /**
     * TC-030 — GBR-08: Azure chưa cấu hình thì đẩy task KHÔNG được coi là lỗi
     * nghiệp vụ — trả 200 và ghi trạng thái NOT_SYNCED.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-030 | POST /pm/tasks/{id}/sync | Azure chưa cấu hình → 200 + NOT_SYNCED")
    void tc030_syncKhiChuaCauHinh() throws Exception {
        Long id = taoTask();

        mvc.perform(post(EP + "/" + id + "/sync"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.azureSyncStatus").value("NOT_SYNCED"));
    }

    /** TC-031 — Ngược lại, kéo dữ liệu VỀ thì phải báo lỗi rõ ràng → 503. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-031 | POST /pm/tasks/import | Azure chưa cấu hình → 503")
    void tc031_importKhiChuaCauHinh() throws Exception {
        mvc.perform(post(EP + "/import").param("projectId", "1"))
           .andExpect(status().isServiceUnavailable())
           .andExpect(jsonPath("$.message").value("Azure DevOps chưa được cấu hình."));
    }

    /** TC-032 — Thiếu tham số bắt buộc. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-032 | POST /pm/tasks/import | thiếu projectId → 400")
    void tc032_importThieuThamSo() throws Exception {
        mvc.perform(post(EP + "/import")).andExpect(status().isBadRequest());
    }
}
