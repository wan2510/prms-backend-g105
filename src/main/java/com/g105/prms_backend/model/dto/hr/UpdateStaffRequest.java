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
 * UC-01 main flow (edit) — same field rules as creation, minus username.
 *
 * <p>Form HR dùng khi sửa hồ sơ nhân viên đã có: giống form thêm mới nhưng bỏ tên
 * đăng nhập (không cho đổi vì tài khoản đã phát cho nhân viên). Bước trong luồng:
 * HR mở chi tiết hồ sơ -> sửa -> service kiểm tra mã nhân viên/email không trùng
 * người khác, ngày kết thúc không sớm hơn ngày bắt đầu, rồi thay toàn bộ danh sách
 * kỹ năng bằng danh sách mới và ghi audit log.</p>
 *
 * <p>Endpoint: PUT /api/hr/staff/{id} — chỉ HR.</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStaffRequest {

    @NotBlank(message = "Họ tên là bắt buộc")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;

    /** Vẫn phải duy nhất, nhưng khi kiểm tra service bỏ qua chính hồ sơ đang sửa. */
    @NotBlank(message = "Mã nhân viên là bắt buộc")
    @Size(max = 20, message = "Mã nhân viên tối đa 20 ký tự")
    private String employeeCode;

    /** Đổi email sẽ cập nhật luôn tài khoản đăng nhập; chỉ báo trùng khi email thuộc về người khác. */
    @NotBlank(message = "Email là bắt buộc")
    @Email(message = "Email không hợp lệ")
    private String email;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    private String phone;

    @NotNull(message = "Vị trí công việc là bắt buộc")
    private Integer jobPositionId;

    @NotNull(message = "Level là bắt buộc")
    private Integer jobLevelId;

    /**
     * Danh sách kỹ năng GỬI LÊN LÀ TOÀN BỘ danh sách sau khi sửa: service xoá hết
     * kỹ năng cũ rồi gán lại theo danh sách này, nên bỏ sót một id nghĩa là gỡ kỹ
     * năng đó khỏi hồ sơ. Vẫn bắt buộc tối thiểu 1 để hồ sơ luôn tìm kiếm được.
     */
    @NotEmpty(message = "Chọn ít nhất một kỹ năng")
    private List<Integer> skillIds;

    @NotBlank(message = "Loại hợp đồng là bắt buộc")
    private String contractType;

    /** "Nhân viên cốt lõi" (tuỳ chọn) — HR đánh dấu để cho phép nhận effort vượt trần. */
    private Boolean coreEmployee;

    /** Ngày vào làm thực tế (activeFrom) nên không được ở tương lai. */
    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    @PastOrPresent(message = "Ngày bắt đầu không được sau ngày hôm nay")
    private LocalDate startDate;

    /** Ngày kết thúc hợp đồng (activeTo); nếu điền thì phải sau ngày bắt đầu. */
    private LocalDate endDate;

    /** Đổi team đồng nghĩa đổi TL quản lý nhân viên này. */
    private Integer teamId;

    private String department;

    /** Mã vai trò hệ thống, cập nhật lại quyền của tài khoản gắn với hồ sơ. */
    @NotBlank(message = "Vai trò hệ thống là bắt buộc")
    private String systemRole;
}
