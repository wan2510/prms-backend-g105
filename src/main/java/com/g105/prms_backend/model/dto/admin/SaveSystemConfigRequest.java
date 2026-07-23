package com.g105.prms_backend.model.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SCR-53 — payload lưu cấu hình Azure DevOps. */
@Data
public class SaveSystemConfigRequest {

    @NotBlank(message = "Organization là bắt buộc")
    @Size(max = 200)
    private String organization;

    /** Để trống/null = GIỮ NGUYÊN PAT đã lưu (cho phép sửa org mà không nhập lại token). */
    @Size(max = 512)
    private String pat;

    @Size(max = 20)
    private String apiVersion;

    @Min(5)
    @Max(1440)
    private Integer syncIntervalMinutes;
}
