package com.g105.prms_backend.model.dto.report;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO đầu vào cho báo cáo định kỳ, dùng chung cho hai bước của luồng: người
 * lập gửi báo cáo mới ({@code POST /api/reports}) và sửa lại báo cáo của chính
 * mình khi cấp trên chưa xử lý ({@code PUT /api/reports/{id}}) — hai bước cùng
 * bộ field và cùng quy tắc nên dùng lại một DTO.
 *
 * <p>Ai gửi: TEAM_LEAD, PROJECT_MANAGER, RESOURCE_MANAGER, HR. Người gửi được
 * lấy từ phiên đăng nhập chứ không truyền trong body, nên không thể lập báo cáo
 * đứng tên người khác. Bước tiếp theo: RM duyệt hoặc từ chối báo cáo.
 *
 * <p>Báo cáo mới tạo nằm ở trạng thái đã gửi và chỉ sửa được khi còn ở trạng
 * thái đó; sau khi RM xử lý thì khoá lại.
 */
@Data
public class CreateReportRequest {
    /**
     * Mã loại báo cáo, phải khớp một mã có trong danh mục loại báo cáo
     * (report_type.code, vd: PROGRESS | RESOURCE_REQUEST | ISSUE); service đối
     * chiếu không phân biệt hoa thường và từ chối mã lạ.
     */
    @NotBlank
    private String typeCode;

    /**
     * Dự án mà báo cáo nói về. Cố ý không bắt buộc vì có loại báo cáo ở tầm
     * chung không gắn với dự án nào; nhưng nếu có giá trị thì dự án phải tồn
     * tại. Giá trị này cũng quyết định PM nào nhìn thấy báo cáo (PM chỉ thấy
     * báo cáo thuộc dự án mình sở hữu, ngoài báo cáo của chính mình).
     */
    private Long projectId;

    /** Nội dung tóm tắt tình hình; bắt buộc vì đây là phần cấp trên đọc để ra quyết định. */
    @NotBlank
    private String summary;
}
