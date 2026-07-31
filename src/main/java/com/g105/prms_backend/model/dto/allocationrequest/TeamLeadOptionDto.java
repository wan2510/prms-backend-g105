package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-49 — Lựa chọn "TL phụ trách" khi PM tạo yêu cầu nguồn lực.
 * staffCount = số nhân viên role STAFF trong team TL đó, giúp PM biết TL nào
 * còn người để đáp ứng.
 *
 * <p>BE → FE, PROJECT_MANAGER nhận. Dùng ở bước PM soạn yêu cầu nguồn lực: chọn
 * đúng TL phụ trách để yêu cầu đi thẳng tới team có khả năng đáp ứng, thay vì
 * để mọi TL cùng nhìn thấy rồi không ai nhận.</p>
 *
 * <p>Endpoint: {@code GET /api/pm/allocation-requests/team-leads} (yêu cầu
 * quyền PROJECT_MANAGER).</p>
 */
@Data
@Builder
public class TeamLeadOptionDto {
    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    /** Số nhân viên trong team của TL, đếm sẵn ở BE làm gợi ý về quy mô team;
     *  đây là con số thô, chưa trừ phần công suất đã bị chiếm. */
    private int staffCount;
}
