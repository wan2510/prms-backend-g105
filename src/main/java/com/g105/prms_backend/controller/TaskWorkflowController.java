package com.g105.prms_backend.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.task.MyTaskDto;
import com.g105.prms_backend.model.dto.task.ReviewTaskRequest;
import com.g105.prms_backend.service.TaskWorkflowService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Màn Timesheet (task-based):
 *   Staff  — xem task được giao & xác nhận hoàn thành.
 *   TL     — xem request của team & duyệt/từ chối.
 * Phân quyền: service luôn kiểm tra quyền sở hữu (Staff = task của mình; TL =
 * task của team mình phụ trách). Route /api/tl/** thêm ràng buộc role TEAM_LEAD.
 * Route /api/staff/** giữ isAuthenticated() vì TL/PM cũng là nhân sự và cũng có
 * task của riêng mình — dữ liệu đã tự giới hạn theo người đăng nhập.
 */
@RestController
@RequiredArgsConstructor
public class TaskWorkflowController {

    private final TaskWorkflowService svc;

    // ── Staff ──
    @GetMapping("/api/staff/my-tasks")
    @PreAuthorize("isAuthenticated()")
    public List<MyTaskDto> myTasks() {
        return svc.listMyTasks();
    }

    @PostMapping("/api/staff/tasks/{id}/accept")
    @PreAuthorize("isAuthenticated()")
    public MyTaskDto accept(@PathVariable Long id) {
        return svc.acceptTask(id);
    }

    @PostMapping("/api/staff/tasks/{id}/confirm")
    @PreAuthorize("isAuthenticated()")
    public MyTaskDto confirm(@PathVariable Long id) {
        return svc.confirmDone(id);
    }

    // ── Reviewer khác (RM duyệt nghỉ phép cần xem task của NV) ──
    @GetMapping("/api/rm/staff/{staffId}/tasks")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','PROJECT_MANAGER','TEAM_LEAD','HR','DIRECTOR')")
    public List<MyTaskDto> tasksOfStaff(@PathVariable Integer staffId) {
        return svc.listByStaff(staffId);
    }

    // ── Team Lead ──
    // Ma trận phân quyền: 2 route /api/tl/** dưới đây trước chỉ yêu cầu
    // isAuthenticated() nên STAFF/HR vẫn gọi được (service chặn nên không lộ dữ
    // liệu, nhưng endpoint vẫn "hở"). Siết về đúng TEAM_LEAD để phòng vệ 2 lớp.
    @GetMapping("/api/tl/timesheet-tasks")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public List<MyTaskDto> teamTasks(@RequestParam(required = false) String status) {
        return svc.listTeamForReview(status);
    }

    @PostMapping("/api/tl/tasks/{id}/review")
    @PreAuthorize("hasRole('TEAM_LEAD')")
    public MyTaskDto review(@PathVariable Long id, @Valid @RequestBody ReviewTaskRequest req) {
        return svc.review(id, req);
    }
}
