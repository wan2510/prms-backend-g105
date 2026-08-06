package com.g105.prms_backend.model.dto.resource;

import java.util.List;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Hồ sơ chi tiết một nhân sự trong kho nguồn lực, backend trả cho
 * RESOURCE_MANAGER và DIRECTOR khi bấm vào một dòng ở màn hình tồn kho:
 * {@code GET /api/resources/{id}}.
 *
 * <p>Dùng ở bước RM cân nhắc có nên phân bổ người này hay không — ngoài thông
 * tin cơ bản còn kèm mức sử dụng hiện tại và danh sách dự án người đó đang
 * tham gia.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceDetailDto {
    private Integer id;
    private String name;
    private String email;
    /** Tên Department của nhân sự; "Chưa gán" khi chưa thuộc team nào. */
    private String department;
    /** Vị trí công việc — service chưa điền, luôn null ở màn hình chi tiết. */
    private String position;
    /** Tên cấp bậc; "Chưa xác định" nếu chưa gán job level. */
    private String level;
    /** Tổng % phân bổ cộng dồn của các assignment còn hiệu lực; có thể > 100 khi quá tải. */
    private int allocationPercent;
    /**
     * Phần công suất còn trống so với trần, do backend tính sẵn
     * ({@code 100 - đỉnh tải}, không âm). Giao diện chỉ hiển thị, không tự trừ.
     */
    private int remainingPercent;

    /**
     * Trạng thái suy ra từ allocationPercent: "over" (> 100%), "allocated"
     * (> 0%), "available" (chưa phân bổ). Khác với danh sách tồn kho, chi tiết
     * KHÔNG xét "on_leave".
     */
    private String status;
    /** Kỹ năng thực tế lấy từ quan hệ nhân sự - skillset. */
    private List<String> skills;
    /** Luôn null: DB không có cột ghi chú cho nhân sự, giữ field để không phá hợp đồng FE. */
    private String note;
    /** Các dự án nhân sự đang tham gia, giúp RM thấy vì sao mức sử dụng lại cao. */
    private List<CurrentAssignmentSummary> currentAssignments;

    /**
     * Tóm tắt một phân công đang hiệu lực của nhân sự, chỉ để hiển thị kèm hồ
     * sơ chi tiết (không dùng cho thao tác sửa phân công).
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CurrentAssignmentSummary {
        private Long assignmentId;
        private String projectName;
        /** Ngày dạng chuỗi đã format sẵn cho FE hiển thị, không phải kiểu ngày tháng. */
        private String startDate;
        /** Rỗng khi phân công chưa ấn định ngày kết thúc. */
        private String endDate;
        /** % phân bổ của riêng phân công này (khác với tổng ở cấp nhân sự). */
        private int allocationPercent;
        /** Vai trò trong dự án; hiện service gán cứng "Developer" vì bảng assignment chưa lưu vai trò. */
        private String role;
    }
}