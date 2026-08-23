package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Hồ sơ nhân sự — bảng gốc mà gần như mọi bảng khác trong PRMS trỏ về. Map
 * bảng `staff`.
 *
 * <p>Phân biệt với {@link Account}: bản ghi ở đây là CON NGƯỜI trong công
 * ty (họ tên, mã nhân viên, phòng ban, vị trí, cấp bậc, kỹ năng), còn
 * Account là thông tin đăng nhập và vai trò. Một nhân viên có tối đa một
 * tài khoản, và cũng có thể chưa có tài khoản nào.
 *
 * <p>Bản ghi do HR tạo, hoặc nhập hàng loạt từ file qua {@link ImportBatch}.
 * Nhân viên nghỉ việc thì đổi {@link #status} chứ không xoá, vì họ vẫn còn
 * dính tới lịch sử phân bổ, timesheet và đơn từ.
 *
 * <p>Cùng một bản ghi đóng nhiều vai tuỳ ngữ cảnh: là PM sở hữu dự án, là TL
 * duyệt/đánh giá, là người bị phân bổ, là người bỏ phiếu xử lý xung đột.
 */
@Entity
@Table(name = "staff")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Staff {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "staff_id")
    private Integer staffId;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    // UC-01 BR-01 / UC-14 BR-01: Employee Code — required on the HR form, unique
    // across all Staff records. Nullable at DB level because legacy rows
    // predate the column; uniqueness is enforced app-side
    // (StaffMemberRepository.findByEmployeeCodeIgnoreCaseAndDeletedFalse).
    @Column(name = "employee_code", length = 50, unique = true)
    private String employeeCode;

    // FDS SCR-07 personal info panel (Name, Email, Phone, Department).
    @Column(name = "phone", length = 20)
    private String phone;

    /**
     * Department mà nhân viên thuộc về (bảng `department`). Quan hệ này quyết định
     * TEAM_LEAD nào được xem, chọn ứng viên và đánh giá kỹ năng cho người này.
     * Đừng nhầm với cột {@link #department} bên dưới — đó là chuỗi tự do.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department team;

    /** Vị trí công việc hiện tại; dùng để lọc ứng viên khi PM xin nhân sự. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id")
    private JobPosition jobPosition;

    /** Cấp bậc hiện tại; được HR nâng lên sau khi duyệt một yêu cầu cập nhật kỹ năng. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_level_id")
    private JobLevel jobLevel;

    // Bộ phận: text tự do (HR nhập tay, không phải dictionary có sẵn) - khớp đúng
    // field "department" (string) mà HREmployeesPage.jsx đang gửi/đọc.
    @Column(name = "department", length = 150)
    private String department;

    // Kỹ năng: nhiều-nhiều với skill_set, qua bảng phụ staff_member_skillset.
    // Đây là tập kỹ năng dùng để đối chiếu với kỹ năng mà yêu cầu nhân sự đòi hỏi;
    // được HR bổ sung sau khi duyệt yêu cầu cập nhật kỹ năng của nhân viên.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "staff_member_skillset", joinColumns = @JoinColumn(name = "staff_id"), inverseJoinColumns = @JoinColumn(name = "skill_id"))
    @Builder.Default
    private Set<SkillSet> skills = new HashSet<>();

    /** Loại hợp đồng; mặc định FULL_TIME khi HR không chọn. */
    @Column(name = "contract_type", nullable = false, length = 30)
    private String contractType;

    /** Ngày bắt đầu và ngày kết thúc làm việc; activeTo còn trống nghĩa là đang làm. */
    @Column(name = "active_from")
    private LocalDate activeFrom;

    @Column(name = "active_to")
    private LocalDate activeTo;

    /**
     * ACTIVE | ON_LEAVE | RESIGNED | TERMINATED (hằng số STAFF_* trong
     * util/HrStatus). Chỉ người ACTIVE mới được đưa vào danh sách ứng viên
     * phân bổ; người ON_LEAVE bị kho nguồn lực loại ra.
     *
     * <p>LƯU Ý: dữ liệu có cả kiểu viết PascalCase của schema gốc
     * ("Active", "OnLeave"...) lẫn kiểu chữ hoa gạch dưới, nên code so sánh
     * status qua HrStatus.is() để bỏ qua khác biệt hoa thường.
     */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Xoá mềm: HR gỡ hồ sơ khỏi danh sách nhưng vẫn giữ mọi tham chiếu lịch sử. */
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    /**
     * "Nhân viên cốt lõi" — do HR đánh dấu. Người cốt lõi được phép nhận effort VƯỢT
     * TRẦN (không bị chặn khi xử lý/đóng xung đột quá tải cố ý); xung đột quá tải vẫn
     * được hệ thống tạo để theo dõi. Nullable — null coi như false; ddl-auto tự thêm cột.
     */
    @Column(name = "core_employee")
    private Boolean coreEmployee;

    /** Tiện ích null-safe: true nếu nhân viên được đánh dấu cốt lõi. */
    public boolean isCore() {
        return Boolean.TRUE.equals(coreEmployee);
    }

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    // Email là cột dùng để đối chiếu khi import và khi tạo tài khoản, nên không được
    // để trống: hồ sơ thiếu email sẽ được gán một địa chỉ nội bộ tạm thời.
    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (email == null) email = (employeeCode != null ? employeeCode : "staff" + System.nanoTime()) + "@prms.local";
    }
}