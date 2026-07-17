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

/** UC-01 main flow (edit) — same field rules as creation, minus username. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStaffRequest {

    @NotBlank(message = "Họ tên là bắt buộc")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;

    @NotBlank(message = "Mã nhân viên là bắt buộc")
    @Size(max = 20, message = "Mã nhân viên tối đa 20 ký tự")
    private String employeeCode;

    @NotBlank(message = "Email là bắt buộc")
    @Email(message = "Email không hợp lệ")
    private String email;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    private String phone;

    @NotNull(message = "Vị trí công việc là bắt buộc")
    private Integer jobPositionId;

    @NotNull(message = "Level là bắt buộc")
    private Integer jobLevelId;

    @NotEmpty(message = "Chọn ít nhất một kỹ năng")
    private List<Integer> skillIds;

    @NotBlank(message = "Loại hợp đồng là bắt buộc")
    private String contractType;

    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    @PastOrPresent(message = "Ngày bắt đầu không được sau ngày hôm nay")
    private LocalDate startDate;

    private LocalDate endDate;

    private Integer teamId;

    private String department;

    @NotBlank(message = "Vai trò hệ thống là bắt buộc")
    private String systemRole;
}
