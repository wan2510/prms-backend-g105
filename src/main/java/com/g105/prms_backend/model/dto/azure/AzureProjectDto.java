package com.g105.prms_backend.model.dto.azure;

import lombok.Builder;
import lombok.Data;

/**
 * EXT-03 — một project trên Azure DevOps.
 *
 * <p>BE → FE, PROJECT_MANAGER nhận. Đây là dữ liệu của hệ thống ngoài, không
 * phải dự án trong PRMS: BE gọi Azure DevOps bằng cấu hình ADMIN đã lưu rồi rút
 * gọn lại. Dùng ở bước PM chọn project Azure tương ứng trước khi xem hoặc tạo
 * work item cho dự án mình quản lý.</p>
 *
 * <p>Endpoint: {@code GET /api/pm/azure/projects} — cả controller yêu cầu quyền
 * PROJECT_MANAGER và chỉ chạy được khi cấu hình Azure DevOps đã sẵn sàng.</p>
 */
@Data
@Builder
public class AzureProjectDto {
    /** Id do Azure DevOps sinh (GUID dạng chuỗi), không liên quan tới projectId
     *  của PRMS. */
    private String id;
    private String name;
    /** Trạng thái project phía Azure (ví dụ wellFormed), giữ nguyên giá trị gốc
     *  để PM nhận ra project đang bị lỗi hoặc đang xoá dở. */
    private String state;
}
