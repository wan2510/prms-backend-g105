package com.g105.prms_backend.model.dto.task;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateTaskRequest {

    @Size(max = 300)
    private String title;

    @Size(max = 2000)
    private String description;

    /** PENDING | RECEIVED | REQUESTING | CHECKED | SUBMITTED | FULFILLED | CANCELLED
     *  (khớp chk_task_status). */
    private String status;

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

    @JsonIgnore
    private boolean scopeIdPresent;

    public void setScopeId(Long scopeId) {
        this.scopeId = scopeId;
        this.scopeIdPresent = true;
    }

    /** Nếu true → đẩy thay đổi title/status sang Azure work item đã liên kết. */
    private boolean syncToAzure;
}
