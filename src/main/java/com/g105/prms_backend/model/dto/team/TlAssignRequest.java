package com.g105.prms_backend.model.dto.team;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * TL gán một thành viên team vào dự án (tạo Allocation).
 *
 * <p>Ai gửi: TEAM_LEAD, qua {@code POST /api/tl/team/assignments}. Service còn
 * kiểm tra nhân sự được gán đúng là thành viên team của TL đang gọi, nên TL
 * không phân công người của team khác.</p>
 *
 * <p>Vị trí trong luồng: bước TL phân công nhân sự vào dự án. Phân công tạo ra
 * ở trạng thái đang hiệu lực, và ngay sau đó hệ thống tự kiểm tra quá tải: nếu
 * tổng phân bổ của người này vượt ngưỡng thì sinh conflict case chứ KHÔNG chặn
 * thao tác.</p>
 */
@Data
public class TlAssignRequest {

    @NotNull(message = "staffId là bắt buộc")
    private Integer staffId;

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /**
     * Số GIỜ kế hoạch dành cho dự án này trong khoảng thời gian bên dưới.
     *
     * <p>Thay cho ô "% phân bổ" nhập tay trước đây: tỉ lệ phân bổ là kết quả của
     * công thức giờ / (ngày công × 8), nên để người dùng gõ thẳng phần trăm sẽ tạo
     * ra một con số không có gì bảo đảm khớp với khối lượng task thật. Service quy
     * đổi qua {@code EffortCalculationService} rồi mới lưu vào cột
     * {@code effort_percent}, đồng thời chặn luôn trường hợp số giờ vượt sức một
     * người trong khoảng đó.
     */
    @NotNull(message = "Số giờ kế hoạch là bắt buộc")
    private java.math.BigDecimal plannedHours;

    @NotNull(message = "Ngày bắt đầu là bắt buộc")
    private LocalDate startDate;

    /** Bắt buộc và phải >= ngày bắt đầu; khoảng thời gian này là căn cứ tính chồng lấn phân bổ. */
    @NotNull(message = "Ngày kết thúc là bắt buộc")
    private LocalDate endDate;

    /**
     * Cờ tùy chọn ghi nhận phân công sang Azure DevOps. Việc đồng bộ chạy theo
     * kiểu best-effort: lỗi Azure chỉ làm trạng thái đồng bộ chuyển FAILED chứ
     * không hủy phân công đã tạo trong PRMS.
     *
     * Nếu true và dự án có liên kết Azure -> tạo work item ghi nhận phân công. */
    private boolean syncToAzure;
}
