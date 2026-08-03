package com.g105.prms_backend.model.dto.resource;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body do RESOURCE_MANAGER gửi khi sửa thông tin hồ sơ nguồn lực của một nhân
 * sự từ màn hình kho nguồn lực: {@code PUT /api/resources/{id}} (chỉ role
 * RESOURCE_MANAGER — controller khóa role ở mức class).
 *
 * <p>Cảnh báo cho người đọc sau: service hiện chỉ kiểm tra nhân sự có tồn tại
 * và cập nhật mốc thời gian sửa đổi, chưa ghi các field dưới đây xuống DB
 * (cấp bậc và team nằm ở bảng khác, kỹ năng đi theo luồng duyệt kỹ năng riêng,
 * còn ghi chú thì không có cột lưu). Đừng nhầm là dữ liệu đã được lưu.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateResourceRequest {
    /** Bắt buộc: cấp bậc là căn cứ để RM so người với yêu cầu nhân sự, không cho gửi rỗng. */
    @NotBlank(message = "Level không được để trống")
    private String level;
    /** Tương ứng tên Department hiển thị ở màn hình tồn kho. */
    private String department;
    /** Danh sách kỹ năng theo TÊN, không phải id. */
    private List<String> skills;
    /** Ghi chú tự do của RM về nhân sự; không có cột tương ứng trong DB. */
    private String note;
}