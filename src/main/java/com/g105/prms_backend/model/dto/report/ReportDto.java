package com.g105.prms_backend.model.dto.report;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO đầu ra mô tả một báo cáo định kỳ. Backend gửi cho client ở bước xem danh
 * sách ({@code GET /api/reports}) và xem chi tiết ({@code GET /api/reports/{id}}),
 * đồng thời là kết quả trả về của các bước tạo, sửa và duyệt báo cáo.
 *
 * <p>Ai nhận: TEAM_LEAD, PROJECT_MANAGER, RESOURCE_MANAGER, HR, DIRECTOR —
 * nhưng phạm vi dữ liệu khác nhau theo vai trò: TL chỉ thấy báo cáo trong team
 * mình, PM thấy báo cáo thuộc dự án mình sở hữu (cộng báo cáo của chính mình),
 * còn RM/HR/DIRECTOR thấy toàn bộ.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportDto {
    private Long reportId;
    // Khớp field `type` mà rmService.getReports/FE Director dùng để filter
    // (report_type.code, vd: PROGRESS | RESOURCE_REQUEST | ISSUE)
    private String type;
    private String typeName;
    private String projectName;
    private String senderName;
    /** SCR-40/41 — FE cần id người gửi để chỉ hiện nút Edit trên report của chính mình. */
    private Integer senderStaffId;
    private Long projectId;
    private String summary;
    /**
     * Trạng thái xử lý báo cáo, lấy nguyên giá trị lưu trong DB (ràng buộc CHECK
     * cho phép DRAFT | SENT | RECEIVED | ARCHIVED | DELETED). Trong luồng hiện
     * tại: báo cáo vừa gửi là SENT (chỉ khi còn SENT người lập mới sửa được),
     * RM duyệt thì chuyển RECEIVED, RM từ chối thì chuyển ARCHIVED — DB không
     * có giá trị 'REJECTED' nên từ chối được thể hiện bằng việc lưu trữ báo cáo.
     */
    private String status;
    /** Người đã xử lý báo cáo; null khi báo cáo còn chờ duyệt. */
    private String reviewedByName;
    /** Ghi chú của người duyệt, đặc biệt hữu ích khi từ chối để người lập biết cần sửa gì. */
    private String reviewNote;
    /** Thời điểm được xử lý; null khi chưa ai duyệt. */
    private OffsetDateTime reviewedAt;
    private OffsetDateTime createdAt;

    // ── Luồng báo cáo DOCX mới ──────────────────────────────────────────
    /** Tiêu đề báo cáo (người gửi đặt, mặc định = tên loại báo cáo). */
    private String title;
    /** Role nhận báo cáo (mã), vd RESOURCE_MANAGER, DIRECTOR. */
    private String recipientRole;
    /** Nhãn hiển thị của role nhận, vd "Resource Manager". */
    private String recipientRoleName;
    /** Kỳ báo cáo, vd "2026-08". */
    private String reportPeriod;
    /** Có file .docx đã nộp để tải về không. */
    private boolean fileAvailable;
    /** Có bản PDF preview do server sinh không (false ⇒ FE tự render docx). */
    private boolean previewAvailable;
}
