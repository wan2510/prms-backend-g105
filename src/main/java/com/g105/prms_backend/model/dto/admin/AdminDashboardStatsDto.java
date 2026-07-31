package com.g105.prms_backend.model.dto.admin;
import lombok.*;

/**
 * Bộ số liệu tổng hợp cho màn hình dashboard của ADMIN (BE → FE, chỉ đọc).
 *
 * <p>Dùng ở bước "mở trang quản trị": FE gọi một lần khi vào dashboard để vẽ
 * các ô đếm nhanh, thay vì gọi từng danh sách rồi tự đếm.</p>
 *
 * <p>Endpoint: {@code GET /api/admin/dashboard/stats} (yêu cầu quyền ADMIN).</p>
 */
@Data @Builder
public class AdminDashboardStatsDto {
    long totalUsers;
    long totalProjectTypes;
    long totalReportTypes;
    /** Số bản ghi nhật ký sinh ra trong NGÀY HÔM NAY — dùng để ADMIN phát hiện
     *  ngay các ngày có hoạt động bất thường; đếm sẵn ở BE vì FE không được
     *  tải toàn bộ audit log chỉ để đếm. */
    long todayLogsCount;
}
