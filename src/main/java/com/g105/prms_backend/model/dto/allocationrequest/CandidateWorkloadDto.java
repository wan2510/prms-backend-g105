package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * Tải công việc của một ứng viên TRONG ĐÚNG khoảng thời gian của yêu cầu
 * nguồn lực đang xét. Dùng cho cả TL (lúc chọn người gửi PM) và PM (lúc duyệt),
 * để người có thẩm quyền nhìn thấy ngay nhân sự đang bận ở dự án nào, bao nhiêu %,
 * từ ngày nào đến ngày nào — thay vì chỉ nhận thông báo lỗi khi đã vượt trần.
 *
 * Mọi con số phần trăm ở đây đều do
 * {@code EffortCalculationService.checkCapacity(...)} tính sẵn và service chỉ chép
 * lại: DTO KHÔNG tự cộng, trừ hay làm tròn gì thêm. Nhờ vậy con số hiển thị luôn
 * khớp với quyết định chặn/cảnh báo của backend.
 *
 * <p><b>Đổi ý nghĩa (giữ nguyên tên field vì frontend đang đọc):</b> các phần trăm
 * dưới đây nay là ĐỈNH tải theo ngày (Peak Daily Utilization) trong khoảng yêu cầu,
 * chứ không còn là tổng cộng dồn phần trăm của các phân bổ giao thời gian. Đỉnh mới
 * là con số phản ánh đúng ngày bận nhất; cộng dồn thì thổi phồng với người có nhiều
 * việc ngắn không trùng ngày, mà vẫn có thể bỏ sót đúng ngày quá tải.
 */
@Data
@Builder
public class CandidateWorkloadDto {

    private Integer staffId;
    private String fullName;

    private boolean isTeamLeadSelf;
    /**
     * Mã nhân viên — cần thiết vì hai người CÙNG TÊN là chuyện bình thường, và khi
     * đó danh sách chọn hiện hai dòng chữ y hệt nhau, Department Lead không có cách
     * nào biết mình đang chọn ai.
     */
    private String employeeCode;
    private String jobPositionName;
    private String jobLevelName;

    /**
     * ĐỈNH tải theo ngày của nhân sự trong khoảng thời gian của yêu cầu này
     * (CapacityCheck.peakPercent) — mức của ngày bận nhất, không phải tổng cộng dồn.
     */
    private BigDecimal usedPercent;

    /** % mà yêu cầu này cần thêm (CapacityCheck.requestPercent). */
    private BigDecimal requestPercent;

    /**
     * Phần còn trống so với trần, đã được CapacityCheck.remainingPercent tính sẵn và
     * kẹp không âm — nơi nhận KHÔNG tự làm phép trừ nào.
     */
    private BigDecimal remainingPercent;

    /**
     * Còn chọn được thoải mái: đỉnh tải cộng thêm yêu cầu này chưa vượt ngưỡng quá
     * tải, và không trùng phân bổ cùng dự án.
     * available = false KHÔNG còn đồng nghĩa với "bị khoá" — xem hardBlocked.
     */
    /**
     * Đỉnh tải DỰ KIẾN sau khi nhận thêm phần công suất của yêu cầu này
     * ({@code usedPercent + requestPercent}). Backend tính sẵn để giao diện vẽ
     * thanh tiến trình mà không phải tự cộng.
     */
    private BigDecimal projectedPercent;

    private boolean available;

    /**
     * TRUE = chặn cứng, không cách nào chọn được (đang có phân bổ trùng thời gian
     * trong CHÍNH dự án này → sẽ vi phạm ràng buộc trùng phân bổ khi PM duyệt).
     * FALSE mà available cũng FALSE = đỉnh tải vượt ngưỡng quá tải: VẪN chọn được,
     * chỉ là sẽ sinh xung đột over-allocation cho RM/Director xử lý (GBR-01).
     */
    private boolean hardBlocked;

    /** Vì sao không chọn được / vì sao nên cân nhắc — hiển thị nguyên văn cho TL/PM. */
    private String blockReason;

    // ── Điều kiện CỨNG (khớp yêu cầu về vị trí / kỹ năng / cấp bậc) ──────────
    // Khác với công suất: đây là các ràng buộc mà một ứng viên PHẢI thoả thì mới
    // gửi được (BE cũng re-validate ở confirm/change). available/hardBlocked ở trên
    // là chuyện công suất; các cờ dưới đây là chuyện phù hợp yêu cầu.

    /**
     * TRUE nếu ứng viên đủ MỌI điều kiện cứng (đúng vị trí + đủ kỹ năng + đạt cấp
     * bậc tối thiểu). eligible = false ⇒ TL không gửi được người này (UI khoá, BE
     * cũng từ chối ở confirm/change).
     */
    private boolean eligible;

    /** Lý do KHÔNG đủ điều kiện (điều kiện cứng đầu tiên vi phạm); null nếu eligible. */
    private String eligibilityReason;

    /** Ứng viên có đúng Vị trí công việc yêu cầu không (true nếu yêu cầu không chỉ định vị trí). */
    private boolean positionMatch;

    /** Ứng viên có ĐỦ tất cả kỹ năng bắt buộc không (true nếu yêu cầu không đòi kỹ năng). */
    private boolean skillMatch;

    /** Danh sách kỹ năng bắt buộc mà ứng viên còn THIẾU (rỗng nếu đủ). */
    private List<String> missingSkillNames;

    /** Ứng viên có ĐẠT cấp bậc tối thiểu yêu cầu không (sort_order >=). true nếu không đòi cấp bậc. */
    private boolean levelMatch;

    /**
     * Ứng viên có cấp bậc CAO HƠN yêu cầu không (over-qualified). Chỉ để HIỂN THỊ
     * (theo chính sách "cấp bậc tối thiểu" hiện hành, người cao hơn VẪN eligible) —
     * giúp TL cân nhắc tránh lãng phí nhân sự cấp cao cho việc cấp thấp.
     */
    private boolean levelExceeds;

    /** Các nhiệm vụ đang chồng lịch với khoảng thời gian của yêu cầu. */
    private List<BusyItem> busyItems;

    /** Một nhiệm vụ đang chiếm thời gian của nhân sự. */
    @Data
    @Builder
    public static class BusyItem {
        /** ALLOCATION = đã phân bổ chính thức; PENDING_REQUEST = đang chờ PM duyệt. */
        private String kind;
        private Long projectId;
        private String projectName;
        private BigDecimal effortPercent;
        private LocalDate startDate;
        private LocalDate endDate;
        private String status;
    }
}