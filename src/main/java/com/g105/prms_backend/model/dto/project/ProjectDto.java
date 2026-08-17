package com.g105.prms_backend.model.dto.project;

import java.time.OffsetDateTime;
import java.time.LocalDate;

import lombok.Builder;
import lombok.Data;

/**
 * DTO đầu ra mô tả một dự án. Backend gửi cho client ở các bước: PM xem danh
 * sách dự án mình sở hữu và DIRECTOR xem read-only toàn bộ dự án
 * ({@code GET /api/pm/projects}), xem chi tiết ({@code GET /api/pm/projects/{id}}),
 * và trả về ngay sau khi tạo hoặc cập nhật dự án ({@code POST}, {@code PUT}).
 */
@Data
@Builder
public class ProjectDto {
    private Long projectId;
    private String projectName;
    /** BF-03: mô tả dự án. */
    private String description;
    /** BF-03: loại dự án (id danh mục) + tên hiển thị. */
    private Integer projectTypeId;
    private String projectTypeName;
    /**
     * Trạng thái dự án. Qua các endpoint của PM chỉ có ba giá trị được đặt:
     * ACTIVE | FULFILLED (đã hoàn thành) | CANCELLED. Dữ liệu cũ trong DB còn
     * có thể mang các giá trị khác của vòng đời dự án, nên client không nên giả
     * định chỉ tồn tại ba giá trị này.
     */
    private String status;
    /** Khoá liên kết sang project bên Azure DevOps; null nghĩa là dự án chưa được liên kết. */
    private String azureDevopsProjectId;
    /** PM sở hữu dự án — chỉ người này mới được sửa dự án và lập kế hoạch cho nó. */
    private Integer ownerPmId;
    private String ownerPmName;
    private LocalDate startDate;
    private LocalDate endDate;
    /** Thời điểm PM đóng dự án; null = dự án chưa đóng / đã kích hoạt lại. */
    private OffsetDateTime closedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    /**
     * Ghi chú kết quả đồng bộ Azure khi tạo dự án (null = không có vấn đề).
     *
     * <p>Chỉ được điền ở phản hồi của bước tạo dự án, khi việc tạo project trên
     * Azure DevOps thất bại: dự án PRMS vẫn tạo thành công, chuỗi này báo cho PM
     * biết phải liên kết Azure lại sau. Không phải dữ liệu lưu trong DB.
     */
    private String azureSyncNote;
}
