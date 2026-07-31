package com.g105.prms_backend.model.dto.admin;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-53 — trạng thái cấu hình Azure DevOps trả về FE.
 * KHÔNG BAO GIỜ chứa PAT plaintext: chỉ patMasked (••••+4 ký tự cuối).
 *
 * <p>BE → FE, chỉ ADMIN nhận. Dùng ở bước xem/kiểm tra cấu hình tích hợp: FE
 * đổ vào form cấu hình, hiển thị trạng thái lần đồng bộ gần nhất và quyết định
 * có bật được nút đồng bộ hay không.</p>
 *
 * <p>Endpoint: {@code GET /api/admin/system-config},
 * {@code PUT /api/admin/system-config}, {@code POST /api/admin/system-config/sync}
 * (yêu cầu quyền ADMIN).</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemConfigDto {
    private String organization;
    /** null nếu chưa lưu PAT trong DB; ngược lại dạng "••••••••abcd". */
    private String patMasked;
    /** Cờ cho FE biết trong DB ĐÃ có token hay chưa, để form hiểu ô PAT bỏ trống
     *  nghĩa là "giữ nguyên token cũ" chứ không phải "xoá token". */
    private boolean patSet;
    private String apiVersion;
    private Integer syncIntervalMinutes;

    /**
     * Tổng hợp từ AzureDevOpsClient.
     * Cờ tính sẵn: đủ organization + PAT để thực sự gọi được Azure DevOps hay
     * chưa. FE dựa vào đây để khoá các chức năng đồng bộ thay vì để người dùng
     * bấm rồi nhận lỗi.
     */
    private boolean configured;
    /**
     * DATABASE | PROPERTIES | NONE.
     * Cho biết cấu hình đang hiệu lực đến từ đâu: bản ghi ADMIN lưu trong DB,
     * hay file cấu hình khi triển khai, hay chưa cấu hình gì. Quan trọng khi
     * gỡ lỗi vì cấu hình trong DB đè lên file cấu hình.
     */
    private String configSource;

    private OffsetDateTime lastSyncAt;
    /**
     * SUCCESS | PARTIAL | FAILED.
     * Kết quả lần đồng bộ gần nhất; PARTIAL nghĩa là có phần dữ liệu đồng bộ
     * được và có phần lỗi, ADMIN cần xem lastSyncMessage để biết phần nào hỏng.
     */
    private String lastSyncStatus;
    private String lastSyncMessage;
    private String updatedBy;
    private OffsetDateTime updatedAt;
}
