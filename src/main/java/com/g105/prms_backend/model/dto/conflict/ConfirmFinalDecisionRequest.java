package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * RM (luồng thống nhất thường) CHỐT một Resolution Type làm Final Decision cho một
 * conflict case, sau khi PM/RM/TL đã đề xuất & bỏ phiếu và thống nhất được phương án.
 *
 * <p>Endpoint: POST /api/conflicts/{id}/final-decision — chỉ RESOURCE_MANAGER.
 * Sau khi chốt, chỉ hành động khớp với type này được thực thi (ResolutionPolicy);
 * Final Decision là bất biến (không đổi type khác) cho tới khi vụ việc đóng.
 */
@Data
public class ConfirmFinalDecisionRequest {

    /**
     * Loại phương án đã thống nhất — phải là một Resolution Type hợp lệ đã có
     * (REBALANCE_ALLOCATION | ADJUST_TIMELINE | SUBSTITUTE_STAFF | INITIATE_TRAINING)
     * và phải trùng optionType của một phương án đã được đề xuất trong vụ việc.
     */
    @NotBlank(message = "Cần chọn loại phương án để chốt Final Decision")
    private String resolutionType;

    /**
     * Ghi chú (tuỳ chọn) của RM cho quyết định chốt phương án cuối — được ghép vào
     * "Nhận định của RM" để mọi role liên quan thấy lý do/hướng dẫn thực thi.
     */
    private String note;
}
