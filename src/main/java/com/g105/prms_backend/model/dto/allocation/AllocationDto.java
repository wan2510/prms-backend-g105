package com.g105.prms_backend.model.dto.allocation;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng phân bổ nhân sự vào dự án, trả về cho RESOURCE_MANAGER xem (BE → FE).
 *
 * <p>Dùng ở bước theo dõi sau phân bổ: khi yêu cầu nguồn lực đã được PM duyệt và
 * hệ thống sinh ra allocation, RM dùng danh sách này để rà ai đang nằm ở dự án
 * nào, bao nhiêu %, trong khoảng thời gian nào — làm đầu vào cho việc xử lý
 * xung đột nguồn lực. Controller chỉ cho phép XEM, mọi thay đổi đi qua các
 * endpoint assignment riêng.</p>
 *
 * <p>Endpoint: {@code GET /api/allocations} (yêu cầu quyền RESOURCE_MANAGER,
 * lọc theo projectId và từ khoá tìm kiếm).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationDto {
    private Long assignmentId;
    private Integer staffId;
    private String staffName;
    private Long projectId;
    private String projectName;
    private String role;
    /** Ngày đã định dạng sẵn yyyy-MM-dd (chuỗi rỗng nếu chưa có), để FE hiển thị
     *  thẳng mà không phải tự xử lý múi giờ. */
    private String startDate;
    private String endDate;
    /** % công suất của nhân sự dành cho dự án này; tổng các phân bổ giao thời
     *  gian của một người vượt 100% chính là dấu hiệu over-allocation mà RM phải
     *  xử lý. */
    private int allocationPercent;
    /**
     * Trạng thái theo THỜI ĐIỂM XEM, do BE tính từ startDate/endDate so với hôm
     * nay chứ không lưu trong DB: UPCOMING = chưa tới ngày bắt đầu, ACTIVE =
     * đang trong khoảng, ENDED = đã qua ngày kết thúc. Tính sẵn ở BE để mọi màn
     * hình hiểu "đang chiếm chỗ" giống nhau.
     */
    /**
     * Phần công suất còn trống của nhân sự so với trần, do backend tính sẵn từ đỉnh
     * tải theo ngày. Giao diện chỉ hiển thị, không được tự làm phép trừ 100 - used.
     */
    private int remainingPercent;

    private String status; // "ACTIVE", "UPCOMING", "ENDED"
}