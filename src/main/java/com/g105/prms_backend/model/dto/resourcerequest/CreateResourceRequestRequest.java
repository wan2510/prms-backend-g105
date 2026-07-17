package com.g105.prms_backend.model.dto.resourcerequest;

import java.time.LocalDate;
import java.util.List;

import lombok.Data;

/**
 * Payload RM gửi khi tạo Resource Request (yêu cầu bổ sung nhân sự) gửi Director.
 *
 * DB-SYNC NOTE: entity lưu trữ là HiringRequest (bảng hiring_request), bảng này
 * KHÔNG có cột project_id / title / priority / needed_by / skill list riêng —
 * chỉ có job_position_id (NOT NULL), job_level_id, quantity, reason.
 * Service sẽ gộp (fold) title/priority/neededBy/justification vào cột `reason`
 * để không mất thông tin RM nhập, đồng thời tự suy luận jobPositionId từ
 * skillName/title nếu FE không gửi kèm (xem ResourceRequestService).
 */
@Data
public class CreateResourceRequestRequest {
    private String title;
    private Long projectId;          // chỉ lưu tham chiếu trong `reason`, chưa có cột riêng
    private Integer jobPositionId;    // optional — nếu không gửi, service sẽ tự suy luận từ skill/title
    private LocalDate neededBy;
    private int headcount;
    private String justification;
    private String priority; // HIGH, MEDIUM, LOW
    private List<SkillRequestDto> skills;

    @Data
    public static class SkillRequestDto {
        private String skillName;
        private String level;
        private int quantity;
    }
}
