package com.g105.prms_backend.model.dto.task;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body do PROJECT_MANAGER gửi khi sửa một task đã tạo:
 * {@code PUT /api/pm/tasks/{id}} (chỉ role PROJECT_MANAGER, và service còn kiểm
 * tra PM có sở hữu dự án chứa task hay không).
 *
 * <p>Vị trí trong luồng: bước điều chỉnh sau khi giao việc — đổi người làm, gắn
 * lại milestone/scope, sửa nội dung. Các bước tiến độ (nhân viên nhận, nộp, PM
 * duyệt) đi theo endpoint riêng chứ không dùng DTO này.</p>
 *
 * <p>Đặc điểm quan trọng: đây là DTO cập nhật MỘT PHẦN. Với ba field tham chiếu
 * (người làm, milestone, scope), gửi thiếu field khác hẳn gửi null tường minh,
 * nên mỗi field đi kèm một cờ *Present được setter tự bật lên (xem bên dưới).</p>
 */
@Data
public class UpdateTaskRequest {

    @Size(max = 300)
    private String title;

    @Size(max = 2000)
    private String description;

    /**
     * Trạng thái task; PM hiếm khi cần đặt tay vì luồng nhận/nộp/duyệt tự đổi.
     * Giá trị lạ bị chặn để không vi phạm CHECK constraint của bảng.
     *
     * PENDING | RECEIVED | REQUESTING | CHECKED | SUBMITTED | FULFILLED | CANCELLED
     *  (khớp chk_task_status). */
    private String status;

    /** Người được giao mới; null tường minh nghĩa là gỡ người khỏi task (xem cờ bên dưới). */
    private Integer assignedStaffId;

    /**
     * SCR-30 — true khi field assignedStaffId XUẤT HIỆN trong JSON request
     * (kể cả giá trị null tường minh). Cho phép phân biệt "không đổi assignee"
     * (field vắng mặt) với "unassign" (assignedStaffId: null). Jackson chỉ gọi
     * setter khi field có mặt trong payload.
     */
    @JsonIgnore
    private boolean assignedStaffIdPresent;

    public void setAssignedStaffId(Integer assignedStaffId) {
        this.assignedStaffId = assignedStaffId;
        this.assignedStaffIdPresent = true;
    }

    private Long milestoneId;

    /** true khi milestoneId XUẤT HIỆN trong JSON (kể cả null tường minh = gỡ khỏi milestone). */
    @JsonIgnore
    private boolean milestoneIdPresent;

    public void setMilestoneId(Long milestoneId) {
        this.milestoneId = milestoneId;
        this.milestoneIdPresent = true;
    }

    private Long scopeId;

    /** Cùng cơ chế như hai cờ trên: true khi scopeId có mặt trong JSON, kể cả khi là null. */
    @JsonIgnore
    private boolean scopeIdPresent;

    public void setScopeId(Long scopeId) {
        this.scopeId = scopeId;
        this.scopeIdPresent = true;
    }

    /**
     * Ngày bắt đầu mới; để trống nghĩa là giữ nguyên. Đổi ngày sẽ làm thay đổi số
     * ngày công của task, kéo theo mức chiếm dụng mỗi ngày thay đổi theo.
     */
    private LocalDate startDate;

    /** Hạn hoàn thành mới; để trống nghĩa là giữ nguyên. */
    private LocalDate dueDate;

    /**
     * Số giờ kế hoạch mới; để trống nghĩa là giữ nguyên. Không thể xoá về null vì
     * task đang hoạt động luôn phải có giờ kế hoạch.
     */
    @DecimalMin(value = "0.01", message = "Số giờ kế hoạch phải lớn hơn 0")
    @DecimalMax(value = "9999.99", message = "Số giờ kế hoạch quá lớn")
    private BigDecimal plannedHours;

    /** BF-03: kỹ năng yêu cầu (id SkillSet); null = giữ nguyên. */
    private Integer requiredSkillId;

    /** BF-03: cấp bậc yêu cầu (id JobLevel); null = giữ nguyên. */
    private Integer jobLevelId;

    /** Nếu true → đẩy thay đổi title/status sang Azure work item đã liên kết. */
    private boolean syncToAzure;
}
