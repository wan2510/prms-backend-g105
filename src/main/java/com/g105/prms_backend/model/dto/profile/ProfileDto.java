package com.g105.prms_backend.model.dto.profile;

import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-02 step 3 — read-only personal information, job level, job position,
 * skillset(s), role and current assignment summary (SCR-02).
 *
 * <p>DTO đầu ra mô tả hồ sơ của chính người đang đăng nhập. Backend gửi ở bước
 * xem hồ sơ ({@code GET /api/profile/me}) và trả lại bản cập nhật sau khi người
 * dùng tự sửa hồ sơ ({@code PUT /api/profile/me}). Mọi vai trò đã đăng nhập đều
 * dùng được, và dữ liệu luôn là của chính người gọi.
 *
 * <p>Phần lớn thông tin ở đây là chỉ đọc với người dùng: chức danh, cấp bậc,
 * skillset, team, trạng thái nhân sự do HR quản lý; người dùng chỉ tự sửa được
 * email. Với tài khoản hệ thống chưa gắn hồ sơ nhân sự (ví dụ tài khoản quản
 * trị), các field thuộc phần nhân sự sẽ để trống.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileDto {

    private Integer staffId;
    private String employeeCode;
    private String fullName;
    private String email;
    private String username;
    private String phone;
    private String team;
    private String contractType;
    private LocalDate joinDate;
    /** Mã vai trò trong hệ thống (ADMIN, DIRECTOR, HR, RESOURCE_MANAGER, PROJECT_MANAGER, TEAM_LEAD, STAFF). */
    private String systemRole;
    /**
     * Trạng thái đã được rút gọn cho giao diện, chỉ nhận "active" hoặc
     * "inactive" — không phải nguyên trạng thái lưu trong DB. Với người có hồ sơ
     * nhân sự thì phản ánh nhân viên còn làm việc hay đã nghỉ; với tài khoản hệ
     * thống không gắn nhân sự thì phản ánh tài khoản còn hiệu lực hay không.
     */
    private String status;

    // UC-02: job info + skills (read-only; editable only by HR via SCR-07)
    private String jobPositionName;
    private String jobLevelName;
    private List<String> skillNames;

    // UC-02: current assignment summary
    /** Chỉ gồm các phân công còn hiệu lực, để người dùng thấy mình đang bận ở đâu. */
    private List<AssignmentSummary> currentAssignments;

    /**
     * Tóm tắt một phân công đang hiệu lực của người dùng: dự án nào, chiếm bao
     * nhiêu công suất và trong khoảng thời gian nào.
     */
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentSummary {
        private Long assignmentId;
        private String projectName;
        /** Phần trăm công suất dành cho dự án này; cộng dồn các phân công là workload hiện tại. */
        private Integer allocationPercent;
        private LocalDate startDate;
        /** Ngày kết thúc dự kiến; null nghĩa là phân công chưa ấn định ngày kết thúc. */
        private LocalDate endDate;
        /** Trạng thái của phân công (không phải trạng thái nhân sự ở ngoài lớp bao). */
        private String status;
    }
}
