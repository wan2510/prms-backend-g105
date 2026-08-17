package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-06/SCR-07 staff row/detail shape.
 *
 * <p>Hồ sơ nhân viên do Backend trả về, dùng chung cho cả dòng trong danh sách lẫn
 * màn hình chi tiết. Người nhận: HR (toàn quyền xem/sửa), RESOURCE_MANAGER và
 * TEAM_LEAD chỉ được xem danh sách.</p>
 *
 * <p>Bước trong luồng: kết quả của mọi thao tác quản lý hồ sơ — xem danh sách, tìm
 * kiếm phân trang, xem chi tiết, và là phản hồi sau khi HR tạo mới / cập nhật /
 * bật tắt trạng thái nhân viên.</p>
 *
 * <p>Endpoint: GET /api/hr/staff, GET /api/hr/staff/search, GET /api/hr/staff/{id},
 * POST /api/hr/staff, PUT /api/hr/staff/{id}, PATCH /api/hr/staff/{id}/toggle-status.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffMemberDto {

    private Integer id;
    private String employeeCode;
    private String fullName;
    // email và username không nằm ở hồ sơ nhân viên mà lấy từ tài khoản đăng nhập
    // gắn với hồ sơ; nếu nhân viên chưa có tài khoản thì hai trường này là null.
    private String email;
    private String username;
    private String phone;

    private String team;
    private Integer teamId;
    private String department;

    private Integer jobPositionId;
    private String jobPositionName;
    private Integer jobLevelId;
    private String jobLevelName;

    private List<Integer> skillIds;
    private List<String> skillNames;

    private String contractType;

    /** "Nhân viên cốt lõi" (HR đánh dấu) — được phép nhận effort vượt trần. */
    private Boolean coreEmployee;

    /** Ngày vào làm (activeFrom trong hồ sơ). */
    private LocalDate startDate;
    /** Ngày kết thúc làm việc (activeTo); null nghĩa là còn làm việc, chưa ấn định ngày nghỉ. */
    private LocalDate endDate;

    /** Mã vai trò của tài khoản gắn với hồ sơ, quyết định nhân viên thấy màn hình nào. */
    private String systemRole;
    /**
     * Rút gọn cho giao diện thành "active" / "inactive": mọi trạng thái khác ACTIVE
     * trong DB (nghỉ việc, tạm ngưng...) đều quy về "inactive". Bộ lọc tìm kiếm cũng
     * chỉ nhận ACTIVE/INACTIVE và ánh xạ ngược lại về trạng thái thật.
     */
    private String status;

    /**
     * Populated ONCE in the create response so HR can hand the credentials to
     * the new staff member (the hash is otherwise unrecoverable). Never
     * persisted, never returned by any other endpoint.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String temporaryPassword;
}
