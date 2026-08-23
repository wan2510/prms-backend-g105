package com.g105.prms_backend.model.dto.admin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Payload ADMIN gửi lên khi thêm mới hoặc sửa một mục danh mục dùng chung
 * (Job Position, Job Level, SkillSet, Project Type, Report Type).
 *
 * <p>Dùng ở bước cấu hình dữ liệu nền, trước khi các luồng nghiệp vụ chạy:
 * chưa có Job Position / Job Level / SkillSet thì PM không tạo được yêu cầu
 * nguồn lực, HR không khai báo được hồ sơ nhân sự.</p>
 *
 * <p>Endpoint: {@code POST}/{@code PUT} trên
 * {@code /api/dictionaries/job-positions}, {@code /api/dictionaries/job-levels},
 * {@code /api/dictionaries/skillsets}, {@code /api/admin/project-types},
 * {@code /api/admin/report-types} — đều yêu cầu quyền ADMIN.</p>
 */
@Data
public class DictionaryRequest {
    /**
     * Bắt buộc và giới hạn 50 ký tự: code là khoá nghiệp vụ được đối chiếu và
     * hiển thị ở nhiều màn hình, phải duy nhất và khớp độ dài cột trong DB nên
     * không cho để trống hay quá dài.
     */
    @NotBlank(message = "Code is required")
    @Size(max = 50)
    String code;

    /** Bắt buộc: đây là nhãn người dùng nhìn thấy trong mọi ô chọn, để trống
     *  sẽ tạo ra mục "vô danh" không ai chọn đúng được. Giới hạn 150 ký tự
     *  theo độ dài cột trong DB. */
    @NotBlank(message = "Name is required")
    @Size(max = 150)
    String name;

    String description;
    /** Thứ tự cấp bậc, chỉ có nghĩa với Job Level; các danh mục khác gửi lên
     *  cũng bị bỏ qua. */
    Integer sortOrder;   // chỉ dùng cho JobLevel
}
