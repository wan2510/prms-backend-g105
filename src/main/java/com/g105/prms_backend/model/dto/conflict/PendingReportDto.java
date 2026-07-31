package com.g105.prms_backend.model.dto.conflict;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng trong bảng "báo cáo chờ xử lý" trên trang chủ của RESOURCE_MANAGER.
 *
 * <p>Backend gửi cho RM ở bước xem tổng quan đầu ngày, trước khi RM mở từng báo
 * cáo do PM/TL gửi lên. Service lấy 5 báo cáo mới nhất còn ở trạng thái SENT.</p>
 *
 * <p>Endpoint: GET /api/conflicts/dashboard/pending-reports — chỉ RESOURCE_MANAGER.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingReportDto {
    private Long id;
    /** Tên dự án của báo cáo; nếu báo cáo không gắn dự án thì lấy tên người gửi, không có thì hiển thị "—". */
    private String team;
    /** Tên loại báo cáo (report type) lấy từ danh mục. */
    private String type;
    /** Thời điểm gửi, đã được đổi sẵn sang chuỗi để FE hiển thị thẳng (rỗng nếu chưa có). */
    private String submitted;
}