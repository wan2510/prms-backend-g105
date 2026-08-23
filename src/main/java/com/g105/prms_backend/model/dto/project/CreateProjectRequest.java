package com.g105.prms_backend.model.dto.project;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO đầu vào cho bước PM khởi tạo một dự án mới, qua endpoint
 * {@code POST /api/pm/projects}.
 *
 * <p>Ai gửi: PROJECT_MANAGER (controller yêu cầu vai trò PROJECT_MANAGER cho
 * toàn bộ nhóm endpoint quản lý dự án; DIRECTOR chỉ được xem danh sách).
 * Người tạo mặc nhiên trở thành PM sở hữu dự án — quyền sở hữu này về sau quyết
 * định ai được sửa dự án, lập kế hoạch milestone/scope và duyệt các việc liên quan.
 *
 * <p>Đây là bước đầu tiên, phải có dự án rồi mới tới lập kế hoạch, xin nhân sự
 * và báo cáo.
 */
@Data
public class CreateProjectRequest {

    @NotBlank(message = "Tên dự án là bắt buộc")
    @Size(max = 250)
    private String projectName;

    /** BF-03: mô tả dự án (tuỳ chọn). Cột description NVARCHAR(MAX) đã có sẵn. */
    @Size(max = 4000)
    private String description;

    /** BF-03: loại dự án (FK ProjectType). Bỏ trống thì service mặc định = 1. */
    private Integer projectTypeId;

    /**
     * Trạng thái khởi tạo. Service chỉ chấp nhận ACTIVE | FULFILLED | CANCELLED
     * (FULFILLED là cách hệ thống ghi nhận "đã hoàn thành" — DB không dùng giá
     * trị COMPLETED). Bỏ trống thì mặc định ACTIVE.
     */
    private String status;

    /**
     * Id dự án Azure DevOps để liên kết/đồng bộ (tuỳ chọn).
     *
     * <p>Điền sẵn khi muốn gắn vào một project Azure DevOps đã tồn tại; khi đó
     * hệ thống không tạo project Azure mới nữa.
     */
    @Size(max = 200)
    private String azureDevopsProjectId;

    /**
     * true (mặc định) = PM tạo dự án thì hệ thống tạo LUÔN project trên Azure DevOps.
     *
     * <p>Kiểu {@code Boolean} để phân biệt "không gửi field" (null → vẫn coi là
     * bật, giữ hành vi mặc định) với "PM chủ động bỏ chọn" (false). Nếu gọi
     * Azure thất bại thì dự án PRMS vẫn được tạo, chỉ kèm ghi chú đồng bộ trong
     * kết quả trả về — sự cố ở hệ thống ngoài không được chặn nghiệp vụ nội bộ.
     */
    private Boolean createAzureProject;

    /** Ngày bắt đầu dự án; cùng với endDate tạo thành khung thời gian mà mọi milestone phải nằm gọn bên trong. */
    private LocalDate startDate;
    /** Ngày kết thúc dự kiến; service từ chối nếu sớm hơn startDate. */
    private LocalDate endDate;
}
