package com.g105.prms_backend.model.dto.team;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * TL gán một thành viên team vào dự án (tạo Assignment).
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
     * % công suất dành cho dự án này. Chặn trong khoảng 1..100 vì đây là tỉ lệ
     * của MỘT phân công; tình trạng quá tải phát sinh khi cộng dồn nhiều phân
     * công chứ không phải từ một dòng vượt 100.
     */
    @NotNull(message = "Tỉ lệ phân bổ là bắt buộc")
    @Min(value = 1, message = "Tỉ lệ phân bổ phải > 0")
    @Max(value = 100, message = "Tỉ lệ phân bổ không vượt quá 100")
    private Integer allocationPercent;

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
