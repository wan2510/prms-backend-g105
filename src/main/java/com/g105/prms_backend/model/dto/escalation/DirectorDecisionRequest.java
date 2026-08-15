package com.g105.prms_backend.model.dto.escalation;
import lombok.Data;
/**
 * Quyết định cuối cùng của giám đốc cho một escalation case.
 *
 * <p>Người gửi: DIRECTOR. Bước trong luồng: sau khi RM đẩy vụ việc lên, Director
 * ghi quyết định — escalation case chuyển sang DECIDED và được lưu mốc thời gian
 * quyết định, sau đó RM mới thực thi (ImplementRequest).</p>
 *
 * <p>Endpoint: POST /api/escalations/{id}/decision — chỉ DIRECTOR. Quyết định chỉ
 * ghi được một lần; gọi lại lần nữa sẽ bị từ chối để giữ tính bất biến của phán quyết.</p>
 */
@Data public class DirectorDecisionRequest {
    /**
     * BF-06 (step 7.1): true = Director BỎ PHIẾU ĐỒNG Ý phương án khuyến nghị của
     * RM (recommendedOption) — không cần nhập text. false = Director tự ra phán
     * quyết mới (step 7.2), khi đó decisionText là bắt buộc.
     */
    boolean approveRecommended;

    /** Nội dung phán quyết mới; bắt buộc khi KHÔNG chọn đồng ý phương án khuyến nghị. */
    String decisionText;

    /**
     * Loại phương án (Resolution Type) mà Director quyết định — để hệ thống ghi Final
     * Decision có kiểu và khoá đúng hành động xử lý (giống Case A). Hợp lệ:
     * REBALANCE_ALLOCATION | ADJUST_TIMELINE | SUBSTITUTE_STAFF | INITIATE_TRAINING.
     * Có thể để trống nếu chọn "đồng ý phương án khuyến nghị" và phương án đó vốn đã
     * là một Resolution Type hợp lệ.
     */
    String resolutionType; }
