package com.g105.prms_backend.model.dto.team;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Dự án TL có thể gán thành viên vào.
 *
 * <p>Ai nhận: TEAM_LEAD, qua {@code GET /api/tl/team/projects}. Dùng ở bước
 * chọn dự án trên biểu mẫu phân công, ngay trước khi gửi {@link TlAssignRequest}.
 * Danh sách gồm mọi dự án chưa bị xóa mềm.</p>
 */
@Data
@AllArgsConstructor
public class TeamProjectOptionDto {
    private Long projectId;
    private String projectName;
    /**
     * True khi dự án đã khai báo mã dự án bên Azure DevOps. FE dựa vào cờ này
     * để quyết định có hiện tùy chọn "đồng bộ sang Azure" hay không — bật đồng
     * bộ cho dự án chưa liên kết thì thao tác đó không có tác dụng.
     */
    private boolean azureLinked;
}
