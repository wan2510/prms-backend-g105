package com.g105.prms_backend.model.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * SCR-53 — payload lưu cấu hình Azure DevOps.
 *
 * <p>ADMIN gửi (FE → BE) ở bước cấu hình tích hợp: khai báo organization và
 * Personal Access Token để hệ thống đồng bộ project/work item của Azure DevOps.
 * Cấu hình này phải có trước thì PM mới dùng được các màn hình Azure.</p>
 *
 * <p>Endpoint: {@code PUT /api/admin/system-config} (yêu cầu quyền ADMIN).</p>
 */
@Data
public class SaveSystemConfigRequest {

    /** Bắt buộc: không có tên organization thì không dựng được URL gọi Azure
     *  DevOps, lưu cấu hình rỗng chỉ làm hỏng tiến trình đồng bộ.
     *  Giới hạn 200 ký tự theo độ dài cột trong DB. */
    @NotBlank(message = "Organization là bắt buộc")
    @Size(max = 200)
    private String organization;

    /** Để trống/null = GIỮ NGUYÊN PAT đã lưu (cho phép sửa org mà không nhập lại token). */
    @Size(max = 512)
    private String pat;

    /** Phiên bản REST API của Azure DevOps; để trống thì dùng mặc định của hệ thống. */
    @Size(max = 20)
    private String apiVersion;

    /**
     * Chu kỳ đồng bộ tính bằng phút. Chặn dưới 5 phút để không gọi Azure quá dày
     * gây nghẽn/khoá token; chặn trên 1440 phút (1 ngày) để dữ liệu dự án không
     * bị cũ quá một ngày làm việc.
     */
    @Min(5)
    @Max(1440)
    private Integer syncIntervalMinutes;
}
