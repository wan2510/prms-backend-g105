package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-01 AF-01 (Add New Staff) request fields — full name, employee code,
 * email, job level, job position, skillsets (>=1), contract type, start date,
 * plus account fields (username, system role) and optional phone/team/department.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateStaffRequest {

    @NotBlank(message = "Họ tên là bắt buộc")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;

    /** UC-01 BR-01: required, unique, max 20 characters. */
    @NotBlank(message = "Mã nhân viên là bắt buộc")
    @Size(max = 20, message = "Mã nhân viên tối đa 20 ký tự")
    private String employeeCode;

    @NotBlank(message = "Email là bắt buộc")
    @Email(message = "Email không hợp lệ")
    private String email;

    @NotBlank(message = "Tên đăng nhập là bắt buộc")
    @Size(max = 100, message = "Tên đăng nhập tối đa 100 ký tự")
    private String username;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    private String phone;

    /** UC-01 BR-02: exactly one existing (active) Job Position. */
    @NotNull(message = "Vị trí công việc là bắt buộc")
    private Integer jobPositionId;

    /** UC-01 BR-02: exactly one existing (active) Job Level. */
    @NotNull(message = "Level là bắt buộc")
    private Integer jobLevelId;

    /** UC-01 BR-02: at least one Skillset entry. */
    @NotEmpty(message = "Chọn ít nhất một kỹ năng")
    private List<Integer> skillIds;

    @NotBlank(message = "Loại hợp đồng là bắt buộc")
    private String contractType;

    /** UC-01: required, cannot be later than today. */
    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    @PastOrPresent(message = "Ngày bắt đầu không được sau ngày hôm nay")
    private LocalDate startDate;

    private LocalDate endDate;

    private Integer teamId;

    private String department;

    @NotBlank(message = "Vai trò hệ thống là bắt buộc")
    private String systemRole;
}
