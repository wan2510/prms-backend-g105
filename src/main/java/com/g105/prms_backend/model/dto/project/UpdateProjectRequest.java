package com.g105.prms_backend.model.dto.project;

import java.time.LocalDate;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO đầu vào cho bước PM cập nhật một dự án đã có, qua endpoint
 * {@code PUT /api/pm/projects/{id}}. Chỉ PM sở hữu dự án mới sửa được; người
 * khác nhận lỗi từ chối truy cập.
 *
 * <p>Đây là DTO cập nhật một phần: mọi field đều không bắt buộc, field nào để
 * null thì giữ nguyên giá trị cũ trong dự án. Vì vậy không có ràng buộc bắt
 * buộc như ở DTO tạo mới, chỉ còn giới hạn độ dài.
 */
@Data
public class UpdateProjectRequest {

    /** Tên mới; bỏ trống hoặc chỉ toàn khoảng trắng thì service bỏ qua, không ghi đè. */
    @Size(max = 250)
    private String projectName;

    /** BF-03: mô tả dự án; null = giữ nguyên. */
    @Size(max = 4000)
    private String description;

    /** BF-03: loại dự án (FK ProjectType); null = giữ nguyên. */
    private Integer projectTypeId;

    /**
     * Trạng thái mới, chỉ chấp nhận ACTIVE | FULFILLED | CANCELLED (FULFILLED
     * mang nghĩa dự án đã hoàn thành; DB không dùng COMPLETED). Giá trị ngoài
     * danh sách sẽ bị từ chối; để null thì giữ nguyên trạng thái hiện tại.
     */
    private String status;

    /** Gắn hoặc đổi liên kết sang project Azure DevOps; gửi chuỗi rỗng đồng nghĩa gỡ liên kết. */
    @Size(max = 200)
    private String azureDevopsProjectId;

    /**
     * Ngày bắt đầu/kết thúc mới. Service ghép giá trị gửi lên với giá trị đang
     * lưu rồi mới kiểm tra, nên dù chỉ đổi một đầu vẫn phải bảo đảm ngày kết
     * thúc không sớm hơn ngày bắt đầu.
     */
    private LocalDate startDate;
    private LocalDate endDate;
}
