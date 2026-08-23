package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;


/**
 * Một mục danh mục dùng chung (BE → FE) cho TẤT CẢ các bảng danh mục:
 * Job Position, Job Level, SkillSet, Project Type, Report Type.
 *
 * <p>Dùng ở hai bước khác nhau: ADMIN xem/sửa danh mục trong màn hình quản trị,
 * và các vai trò nghiệp vụ (PM, TL, HR, RM...) đọc danh mục để đổ dữ liệu vào
 * các ô chọn khi tạo yêu cầu nguồn lực, hồ sơ nhân sự hay báo cáo.</p>
 *
 * <p>Endpoint: {@code GET|POST|PUT|PATCH /api/dictionaries/job-positions},
 * {@code /api/dictionaries/job-levels}, {@code /api/dictionaries/skillsets},
 * {@code /api/admin/project-types}, {@code /api/admin/report-types}. Thao tác
 * ghi chỉ dành cho ADMIN; thao tác đọc mở cho nhiều vai trò vì các form nghiệp
 * vụ đều cần danh mục này.</p>
 *
 * <p>Vì gộp nhiều bảng nên có field chỉ có nghĩa với một vài loại danh mục —
 * xem ghi chú ở từng field.</p>
 */
@Data @Builder
public class DictionaryItemDto {
    Integer id;
    String code;
    String name;
    String description;
    /** Cờ còn hiệu lực: mục bị tắt vẫn giữ lại để dữ liệu cũ không gãy tham chiếu,
     *  nhưng không được chọn khi tạo bản ghi mới. */
    Boolean active;       // null cho JobLevel (không có is_active)
    /** Thứ tự cấp bậc (Fresher → Junior → Senior...); quyết định thứ tự hiển thị
     *  và cách so sánh "cấp cao hơn" khi đối chiếu với yêu cầu nguồn lực. */
    Integer sortOrder;    // chỉ dùng cho JobLevel
    OffsetDateTime createdAt;
    OffsetDateTime updatedAt;
}
