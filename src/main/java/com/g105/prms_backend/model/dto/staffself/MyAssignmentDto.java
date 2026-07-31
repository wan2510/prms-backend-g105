package com.g105.prms_backend.model.dto.staffself;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.Builder;
import lombok.Data;

/**
 * DTO chỉ đọc: một dòng phân công dự án của CHÍNH người đang đăng nhập.
 *
 * <p>Ai nhận: bất kỳ role nào đã đăng nhập, nhưng luôn chỉ thấy dữ liệu của
 * bản thân vì service lấy nhân sự từ phiên đăng nhập chứ không nhận id từ
 * client. Dùng ở bước nhân viên tự tra cứu: {@code GET /api/staff/my-assignments}
 * (toàn bộ lịch sử) và {@code GET /api/staff/my-schedule} (chỉ phân công đang
 * hoặc sắp diễn ra, dùng để tính workload).</p>
 *
 * SCR-24 — Phân bổ của chính nhân sự đăng nhập.
 * Bổ sung PM phụ trách / team / mã dự án để Staff biết mình được phân bổ vào đâu,
 * do ai quản lý. Không đổi schema — tất cả đọc từ quan hệ sẵn có.
 */
@Data
@Builder
public class MyAssignmentDto {

    Long assignmentId;
    Long projectId;
    String projectCode;
    String projectName;
    String projectManagerName;   // project.ownerPm.fullName
    String teamName;             // staff.team.teamName
    /** % công suất dành cho riêng dự án này; cộng dồn nhiều dòng có thể vượt 100% khi bị quá tải. */
    BigDecimal allocationPercent;
    LocalDate startDate;
    /** Null khi phân công chưa ấn định ngày kết thúc (kéo dài theo dự án). */
    LocalDate endDate;
    /** Vòng đời phân công: mới đề xuất -> được xác nhận -> đang chạy -> kết thúc, hoặc bị hủy. */
    String status;  // Proposed | Confirmed | Active | Completed | Cancelled
}
