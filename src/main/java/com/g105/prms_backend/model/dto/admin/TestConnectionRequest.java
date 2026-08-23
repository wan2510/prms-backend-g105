package com.g105.prms_backend.model.dto.admin;

import lombok.Data;

/**
 * SCR-53 — Test Connection: cho phép test credential đang nhập trên form
 * TRƯỚC khi lưu; cả 2 field null → test config đang hiệu lực.
 *
 * <p>ADMIN gửi (FE → BE) ở bước ngay trước khi lưu cấu hình Azure DevOps: thử
 * gọi Azure bằng thông tin vừa nhập để không ghi đè một cấu hình đang chạy tốt
 * bằng một cặp organization/PAT sai.</p>
 *
 * <p>Endpoint: {@code POST /api/admin/system-config/test} (yêu cầu quyền ADMIN;
 * body là tuỳ chọn).</p>
 */
@Data
public class TestConnectionRequest {
    private String organization;
    private String pat;
}
