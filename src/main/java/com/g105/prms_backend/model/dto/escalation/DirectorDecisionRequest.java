package com.g105.prms_backend.model.dto.escalation;
import jakarta.validation.constraints.NotBlank; import lombok.Data;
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
    /** Nội dung phán quyết dạng văn bản; bắt buộc vì đây là căn cứ để RM thực thi và để đối chiếu về sau. */
    @NotBlank String decisionText; }
