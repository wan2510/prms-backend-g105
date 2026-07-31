package com.g105.prms_backend.model.dto.team;

import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * Thành viên trong team của TL, kèm tình trạng phân bổ hiện tại.
 *
 * <p>Ai nhận: TEAM_LEAD (controller khóa role ở mức class, và service chỉ trả
 * về nhân sự thuộc team do chính TL đó phụ trách). Dùng ở hai bước:
 * {@code GET /api/tl/team/members} để xem toàn bộ team, và
 * {@code GET /api/tl/team/staff-candidates} khi cần danh sách hẹp hơn — chỉ
 * người có role STAFF — để chọn phân công vào dự án.</p>
 */
@Data
@Builder
public class TlTeamMemberDto {
    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    private String jobLevelName;
    /** Tình trạng nhân sự trong hồ sơ (đang làm việc, nghỉ phép, đã nghỉ việc...). */
    private String status;
    /**
     * Tổng % phân bổ cộng dồn trên các dự án; vượt 100 nghĩa là quá tải. Hệ
     * thống không chặn cứng mà chỉ cảnh báo và sinh conflict case, nên TL cần
     * nhìn con số này trước khi giao thêm việc.
     */
    private int totalAllocationPercent;
    /** Số dự án đang tham gia, đi kèm danh sách tên bên dưới. */
    private int activeProjectCount;
    /** Tên các dự án đang tham gia, làm phẳng sẵn để TL không phải mở từng phân công. */
    private List<String> projectNames;
}
