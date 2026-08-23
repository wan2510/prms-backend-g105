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
 *
 * <p>Form 14 trường do HR nhập khi thêm nhân viên mới. Bước trong luồng: HR khai
 * báo hồ sơ -> service kiểm tra trùng mã nhân viên/email/tên đăng nhập -> tạo
 * Staff (trạng thái ACTIVE) kèm một Account với mật khẩu tạm sinh ngẫu
 * nhiên -> trả về StaffMemberDto có kèm mật khẩu tạm đúng một lần.</p>
 *
 * <p>Endpoint: POST /api/hr/staff — chỉ HR.</p>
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

    /**
     * TỰ SINH: để trống thì hệ thống tự sinh theo vai trò + số thứ tự (vd PM-031).
     * Nếu có gửi (vd luồng import) thì phải duy nhất; service từ chối mã đã dùng.
     */
    @Size(max = 20, message = "Mã nhân viên tối đa 20 ký tự")
    private String employeeCode;

    /** Email đăng nhập/liên hệ; phải là duy nhất vì được gắn vào tài khoản của nhân viên. */
    @NotBlank(message = "Email là bắt buộc")
    @Email(message = "Email không hợp lệ")
    private String email;

    /**
     * TỰ SINH: để trống thì hệ thống tự sinh theo họ tên + số thứ tự (vd quanna31).
     * Không sửa được ở form cập nhật.
     */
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

    /**
     * UC-01 BR-02: at least one SkillSet entry.
     * Bắt buộc tối thiểu 1 kỹ năng vì skillset là căn cứ để RM/TL tìm ứng viên phù
     * hợp cho yêu cầu nhân sự; service còn từ chối các kỹ năng đã ngừng hoạt động.
     */
    @NotEmpty(message = "Chọn ít nhất một kỹ năng")
    private List<Integer> skillIds;

    @NotBlank(message = "Loại hợp đồng là bắt buộc")
    private String contractType;

    /** "Nhân viên cốt lõi" (tuỳ chọn) — HR đánh dấu để cho phép nhận effort vượt trần. */
    private Boolean coreEmployee;

    /**
     * UC-01: required, cannot be later than today.
     * Đây là ngày bắt đầu làm việc thực tế (lưu vào activeFrom) nên không cho phép
     * nằm ở tương lai; cũng là mốc để báo cáo nhân sự đếm "nhân viên mới trong kỳ".
     */
    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    @PastOrPresent(message = "Ngày bắt đầu không được sau ngày hôm nay")
    private LocalDate startDate;

    /**
     * Ngày kết thúc hợp đồng (activeTo), để trống nếu chưa xác định. Service chặn
     * ngày kết thúc sớm hơn ngày bắt đầu; đây cũng là mốc để thống kê nghỉ việc.
     */
    private LocalDate endDate;

    /** Department trực thuộc — quyết định TL nào quản lý nhân viên này; có thể để trống. */
    private Integer teamId;

    private String department;

    /** Mã vai trò cấp cho tài khoản mới (ADMIN, HR, RESOURCE_MANAGER, PROJECT_MANAGER, TEAM_LEAD, STAFF...). */
    @NotBlank(message = "Vai trò hệ thống là bắt buộc")
    private String systemRole;
}
