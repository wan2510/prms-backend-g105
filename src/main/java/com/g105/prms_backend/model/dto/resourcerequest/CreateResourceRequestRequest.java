package com.g105.prms_backend.model.dto.resourcerequest;

import java.time.LocalDate;
import java.util.List;

import lombok.Data;

/**
 * Payload RM gửi khi tạo Resource Request (yêu cầu bổ sung nhân sự) gửi Director.
 *
 * <p>Ai gửi và ở bước nào: RESOURCE_MANAGER gửi ở bước mở đầu, qua endpoint
 * {@code POST /api/resource-requests} (controller yêu cầu role
 * RESOURCE_MANAGER). Bản ghi sinh ra ở trạng thái PENDING chờ DIRECTOR duyệt;
 * RM còn thu hồi được ({@code POST /api/resource-requests/{id}/recall}) chừng
 * nào phiếu vẫn còn PENDING. Endpoint {@code /submit} chỉ là no-op giữ tương
 * thích FE vì bảng không có giai đoạn DRAFT.</p>
 *
 * <p>Đây là biến thể "nhẹ" của luồng tuyển dụng: không có validation
 * (@Valid không được đặt ở controller) nên mọi field đều tùy chọn, service tự
 * bù giá trị mặc định — headcount bị ép tối thiểu 1, priority mặc định MEDIUM,
 * và jobPosition được suy luận nếu thiếu.</p>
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
    /** Tiêu đề ngắn; trở thành dòng đầu tiên của chuỗi `reason` gộp. */
    private String title;
    private Long projectId;          // chỉ lưu tham chiếu trong `reason`, chưa có cột riêng
    private Integer jobPositionId;    // optional — nếu không gửi, service sẽ tự suy luận từ skill/title
    /** Hạn cần có người; đi vào dòng "Cần trước:" của chuỗi `reason`, "N/A" nếu bỏ trống. */
    private LocalDate neededBy;
    /** Số người cần bổ sung; service ép về tối thiểu 1 để không tạo phiếu xin 0 người. */
    private int headcount;
    /** Diễn giải nhu cầu — phần Director đọc để quyết định; nằm ở dòng "Lý do:" của `reason`. */
    private String justification;
    /** Độ ưu tiên dạng chuỗi tự do; service viết hoa, mặc định MEDIUM khi thiếu. */
    private String priority; // HIGH, MEDIUM, LOW
    /**
     * Danh sách kỹ năng mong muốn. Cảnh báo: bảng hiring_request ở luồng này
     * không lưu quan hệ kỹ năng, service CHỈ lấy phần tử ĐẦU TIÊN để ghép vào
     * dòng "Skill:" của chuỗi `reason`; các phần tử còn lại bị bỏ qua. Phần tử
     * đầu cũng được dùng làm từ khóa suy luận vị trí công việc khi thiếu
     * jobPositionId.
     */
    private List<SkillRequestDto> skills;

    /** Một dòng kỹ năng mong muốn; chỉ mang tính mô tả, không map sang bảng nào. */
    @Data
    public static class SkillRequestDto {
        private String skillName;
        private String level;
        private int quantity;
    }
}
