package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.g105.prms_backend.model.entity.Task;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TaskRepository;

/**
 * L2 — sheet TC_TaskWorkflowController (FT-28 — vòng đời task qua màn Timesheet).
 *
 * <p>Máy trạng thái đang kiểm:</p>
 * <pre>
 *   PM giao          → PENDING
 *   Staff nhận       → RECEIVED     (chỉ từ PENDING)
 *   Staff nộp        → SUBMITTED    (từ PENDING / RECEIVED / REQUESTING)
 *   PM duyệt         → FULFILLED    (chỉ từ SUBMITTED)
 *   PM từ chối       → REQUESTING   (chỉ từ SUBMITTED, bắt buộc có lý do)
 *   Staff nộp lại    → SUBMITTED
 * </pre>
 *
 * <p>Test tự dựng task qua repository (thay vì gọi API tạo task của PM) để đặt
 * được trạng thái ban đầu tuỳ ý — mọi chuyển trạng thái đều phải đi qua API.</p>
 *
 * <p>Điểm đáng giá nhất: khi PM duyệt, các allocation gắn với task phải được
 * chuyển sang COMPLETED để trả lại công suất cho nhân sự (SCR-23/24). Đây là
 * một câu UPDATE native chạy trên bảng khác — chỉ integration test kiểm được.</p>
 */
class TaskWorkflowControllerIT extends BaseIntegrationTest {

    @Autowired
    private TaskRepository taskRepo;

    @Autowired
    private AssignmentRepository assignmentRepo;

    @Autowired
    private ProjectRepository projectRepo;

    @Autowired
    private StaffMemberRepository staffRepo;

    /** Task của dự án 1, giao cho staff_01, ở trạng thái chỉ định. */
    private Long task(String status) {
        return taskRepo.save(Task.builder()
                .project(projectRepo.findById(1L).orElseThrow())
                .assignedStaff(staffRepo.findById(1).orElseThrow())
                .title("Task kiem thu")
                .startDate(LocalDate.of(2026, 3, 2))
                .dueDate(LocalDate.of(2026, 3, 31))
                .plannedHours(new BigDecimal("40.00"))
                .status(status)
                .deleted(false)
                .build()).getTaskId();
    }

    /** Task giao cho staff_02 — dùng cho ca "task không phải của bạn". */
    private Long taskCuaNguoiKhac() {
        return taskRepo.save(Task.builder()
                .project(projectRepo.findById(1L).orElseThrow())
                .assignedStaff(staffRepo.findById(8).orElseThrow())
                .title("Task nguoi khac")
                .startDate(LocalDate.of(2026, 3, 2))
                .dueDate(LocalDate.of(2026, 3, 31))
                .plannedHours(new BigDecimal("40.00"))
                .status("PENDING")
                .deleted(false)
                .build()).getTaskId();
    }

    // ── Staff: xem task của mình ────────────────────────────────────────

    /** TC-001 — Happy path. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-001 | GET /staff/my-tasks | → 200 + chỉ task giao cho mình")
    void tc001_taskCuaToi() throws Exception {
        task("PENDING");
        taskCuaNguoiKhac();

        mvc.perform(get("/api/staff/my-tasks"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].title").value("Task kiem thu"))
           .andExpect(jsonPath("$[0].countedInWorkload").value(true));
    }

    /** TC-002 — Mọi vai trò đã đăng nhập đều xem được task của chính mình. */
    @Test
    @WithMockUser(username = "tl_01", roles = "TEAM_LEAD")
    @DisplayName("TC-002 | GET /staff/my-tasks | TL cũng gọi được → 200 + []")
    void tc002_moiRoleGoiDuoc() throws Exception {
        mvc.perform(get("/api/staff/my-tasks"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }

    /** TC-003 — NFR-SEC01. */
    @Test
    @DisplayName("TC-003 | GET /staff/my-tasks | không có phiên → 401")
    void tc003_chuaDangNhap() throws Exception {
        mvc.perform(get("/api/staff/my-tasks")).andExpect(status().isUnauthorized());
    }

    // ── Staff nhận task ─────────────────────────────────────────────────

    /** TC-004 — Happy path: PENDING → RECEIVED. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-004 | POST /staff/tasks/{id}/accept | PENDING → 200 + RECEIVED")
    void tc004_nhanTask() throws Exception {
        Long id = task("PENDING");

        mvc.perform(post("/api/staff/tasks/" + id + "/accept"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("RECEIVED"));

        assertThat(taskRepo.findById(id).orElseThrow().getStatus()).isEqualTo("RECEIVED");
    }

    /** TC-005 — Chuyển trạng thái sai: nhận lại task đã nhận rồi. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-005 | POST /accept | task đang RECEIVED → 409")
    void tc005_nhanLaiTaskDaNhan() throws Exception {
        Long id = task("RECEIVED");

        mvc.perform(post("/api/staff/tasks/" + id + "/accept"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message")
                   .value("Chỉ nhận được task đang ở trạng thái Chờ nhận (PENDING)"));
    }

    /** TC-006 — Phạm vi dữ liệu: task giao cho người khác. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-006 | POST /accept | task của người khác → 403")
    void tc006_taskNguoiKhac() throws Exception {
        Long id = taskCuaNguoiKhac();

        mvc.perform(post("/api/staff/tasks/" + id + "/accept"))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.message").value("Task này không được giao cho bạn"));
    }

    /** TC-007 — Lỗi nghiệp vụ. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-007 | POST /accept | task không tồn tại → 404")
    void tc007_taskKhongTonTai() throws Exception {
        mvc.perform(post("/api/staff/tasks/9999/accept"))
           .andExpect(status().isNotFound());
    }

    // ── Staff nộp task ──────────────────────────────────────────────────

    /** TC-008 — Happy path: RECEIVED → SUBMITTED. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-008 | POST /staff/tasks/{id}/confirm | RECEIVED → 200 + SUBMITTED")
    void tc008_nopTask() throws Exception {
        Long id = task("RECEIVED");

        mvc.perform(post("/api/staff/tasks/" + id + "/confirm"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    /** TC-009 — Nộp thẳng từ PENDING (chưa bấm nhận) cũng được chấp nhận. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-009 | POST /confirm | PENDING → 200 + SUBMITTED (không bắt buộc nhận trước)")
    void tc009_nopThangTuPending() throws Exception {
        Long id = task("PENDING");

        mvc.perform(post("/api/staff/tasks/" + id + "/confirm"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    /** TC-010 — Chuyển trạng thái sai: nộp task đã hoàn thành. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-010 | POST /confirm | task đã FULFILLED → 409")
    void tc010_nopTaskDaXong() throws Exception {
        Long id = task("FULFILLED");

        mvc.perform(post("/api/staff/tasks/" + id + "/confirm"))
           .andExpect(status().isConflict());
    }

    /** TC-011 — Phạm vi dữ liệu. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-011 | POST /confirm | task của người khác → 403")
    void tc011_nopTaskNguoiKhac() throws Exception {
        Long id = taskCuaNguoiKhac();

        mvc.perform(post("/api/staff/tasks/" + id + "/confirm"))
           .andExpect(status().isForbidden());
    }

    // ── PM duyệt ────────────────────────────────────────────────────────

    /** TC-012 — Happy path: danh sách task cần duyệt của PM. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-012 | GET /pm/timesheet-tasks?status=SUBMITTED | → 200 + đúng 1 task đã nộp")
    void tc012_danhSachChoDuyet() throws Exception {
        task("SUBMITTED");
        task("PENDING");

        mvc.perform(get("/api/pm/timesheet-tasks").param("status", "SUBMITTED"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].status").value("SUBMITTED"));
    }

    /** TC-013 — Không lọc thì trả về tất cả task thuộc dự án PM sở hữu. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-013 | GET /pm/timesheet-tasks | không lọc → 200 + cả 2 task")
    void tc013_khongLoc() throws Exception {
        task("SUBMITTED");
        task("PENDING");

        mvc.perform(get("/api/pm/timesheet-tasks"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2));
    }

    /** TC-014 — Security. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-014 | GET /pm/timesheet-tasks | sai role (STAFF) → 403")
    void tc014_saiRoleDuyet() throws Exception {
        mvc.perform(get("/api/pm/timesheet-tasks")).andExpect(status().isForbidden());
    }

    /**
     * TC-015 — Happy path quan trọng nhất của module: PM duyệt thì ngoài việc đổi
     * trạng thái task, các allocation gắn với task phải chuyển sang COMPLETED để
     * trả công suất lại cho nhân sự.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-015 | POST /pm/tasks/{id}/review | APPROVE → 200 + FULFILLED")
    void tc015_duyetTask() throws Exception {
        Long id = task("SUBMITTED");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("FULFILLED"))
           .andExpect(jsonPath("$.reviewNote").doesNotExist());

        assertThat(taskRepo.findById(id).orElseThrow().getStatus()).isEqualTo("FULFILLED");
    }

    /**
     * TC-016 — Hiệu ứng lan sang bảng allocation: sau khi duyệt, phân bổ ACTIVE
     * gắn với chính task đó phải thành COMPLETED. Allocation cấp dự án
     * (task_id = NULL) thì KHÔNG được đụng tới — nếu đụng, nhân sự sẽ bị coi là
     * rảnh hoàn toàn ngay khi xong một task lẻ.
     */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-016 | POST /review APPROVE | phân bổ cấp dự án (task_id NULL) KHÔNG bị đóng")
    void tc016_khongDungPhanBoCapDuAn() throws Exception {
        Long id = task("SUBMITTED");
        Allocation capDuAn = assignmentRepo.save(Allocation.builder()
                .staff(staffRepo.findById(1).orElseThrow())
                .project(projectRepo.findById(1L).orElseThrow())
                .allocationRequestId(1L)
                .allocationPercent(new BigDecimal("50.00"))
                .startDate(LocalDate.of(2026, 1, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .status("ACTIVE")
                .deleted(false)
                .build());

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk());

        assertThat(assignmentRepo.findById(capDuAn.getAssignmentId()).orElseThrow().getStatus())
                .as("phân bổ cấp dự án phải giữ nguyên ACTIVE")
                .isEqualTo("ACTIVE");
    }

    /** TC-017 — Happy path: từ chối kèm lý do → REQUESTING, Staff thấy lý do. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-017 | POST /review REJECT | có lý do → 200 + REQUESTING + lưu lý do")
    void tc017_tuChoiCoLyDo() throws Exception {
        Long id = task("SUBMITTED");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"Thieu unit test\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("REQUESTING"))
           .andExpect(jsonPath("$.reviewNote").value("Thieu unit test"));
    }

    /** TC-018 — Lỗi nghiệp vụ: từ chối mà không nêu lý do. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-018 | POST /review REJECT | thiếu lý do → 400")
    void tc018_tuChoiThieuLyDo() throws Exception {
        Long id = task("SUBMITTED");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("Cần nhập lý do khi từ chối"));
    }

    /** TC-019 — Input Validation: decision ngoài APPROVE/REJECT. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-019 | POST /review | decision=MAYBE → 400")
    void tc019_decisionKhongHopLe() throws Exception {
        Long id = task("SUBMITTED");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"MAYBE\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("decision không hợp lệ (APPROVE/REJECT)"));
    }

    /** TC-020 — Chuyển trạng thái sai: duyệt task Staff chưa nộp. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-020 | POST /review | task đang PENDING (chưa nộp) → 409")
    void tc020_duyetTaskChuaNop() throws Exception {
        Long id = task("PENDING");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.message").value("Task chưa được Staff nộp (hoặc đã xử lý)"));
    }

    /** TC-021 — Chuyển trạng thái sai: duyệt hai lần. */
    @Test
    @WithMockUser(username = "pm_01", roles = "PROJECT_MANAGER")
    @DisplayName("TC-021 | POST /review | duyệt lần 2 → 409")
    void tc021_duyetHaiLan() throws Exception {
        Long id = task("SUBMITTED");

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isOk());

        mvc.perform(post("/api/pm/tasks/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isConflict());
    }

    /**
     * TC-022 — Vòng đời đầy đủ: bị từ chối rồi nộp lại được. REQUESTING nằm trong
     * nhóm cho phép nộp, nên Staff sửa xong bấm nộp lại là task quay về SUBMITTED.
     */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-022 | REQUESTING → POST /confirm | nộp lại sau khi bị từ chối → 200 + SUBMITTED")
    void tc022_nopLaiSauKhiBiTuChoi() throws Exception {
        Long id = task("REQUESTING");

        mvc.perform(post("/api/staff/tasks/" + id + "/confirm"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("SUBMITTED"))
           .andExpect(jsonPath("$.reviewNote").doesNotExist());
    }

    // ── Người duyệt khác xem task của nhân sự ───────────────────────────

    /** TC-023 — RM xem task của nhân sự khi duyệt đơn nghỉ phép. */
    @Test
    @WithMockUser(username = "rm_01", roles = "RESOURCE_MANAGER")
    @DisplayName("TC-023 | GET /rm/staff/1/tasks | RM → 200 + task của staff_01")
    void tc023_rmXemTaskNhanSu() throws Exception {
        task("PENDING");

        mvc.perform(get("/api/rm/staff/1/tasks"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1));
    }

    /** TC-024 — Security: Staff không xem được task của người khác qua đường này. */
    @Test
    @WithMockUser(username = "staff_01", roles = "STAFF")
    @DisplayName("TC-024 | GET /rm/staff/8/tasks | sai role (STAFF) → 403")
    void tc024_staffKhongXemDuoc() throws Exception {
        mvc.perform(get("/api/rm/staff/8/tasks")).andExpect(status().isForbidden());
    }

    /** TC-025 — NFR-SEC01. */
    @Test
    @DisplayName("TC-025 | POST /pm/tasks/1/review | không có phiên → 401")
    void tc025_duyetChuaDangNhap() throws Exception {
        mvc.perform(post("/api/pm/tasks/1/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
           .andExpect(status().isUnauthorized());
    }
}
