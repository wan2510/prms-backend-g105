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
 *   Staff  — xem task được giao, nhận task & NỘP task đã làm xong.
 *   PM     — xem task Staff nộp về & duyệt / từ chối (kèm lý do).
 * Phân quyền: service luôn kiểm tra quyền sở hữu (Staff = task của mình; PM =
 * task thuộc dự án mình sở hữu). Route /api/pm/** thêm ràng buộc role PROJECT_MANAGER.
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

    // ── Project Manager (duyệt task Staff nộp về) ──
    // Trước đây 2 route này nằm ở /api/tl/** do TL duyệt. Đã chuyển sang PM: PM là
    // người ra đề bài nên hiểu task rõ nhất; TL chỉ đề xuất nhân sự lên cho PM duyệt.
    // Service vẫn kiểm tra PM sở hữu dự án -> phòng vệ 2 lớp cùng @PreAuthorize.
    @GetMapping("/api/pm/timesheet-tasks")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public List<MyTaskDto> tasksForReview(@RequestParam(required = false) String status) {
        return svc.listForReview(status);
    }

    @PostMapping("/api/pm/tasks/{id}/review")
    @PreAuthorize("hasRole('PROJECT_MANAGER')")
    public MyTaskDto review(@PathVariable Long id, @Valid @RequestBody ReviewTaskRequest req) {
        return svc.review(id, req);
    }
}
