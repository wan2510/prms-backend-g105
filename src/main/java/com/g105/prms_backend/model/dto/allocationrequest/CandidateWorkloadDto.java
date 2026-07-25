package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-48 — Tải công việc của một ứng viên TRONG ĐÚNG khoảng thời gian của yêu cầu
 * nguồn lực đang xét. Dùng cho cả TL (lúc chọn người gửi PM) và PM (lúc duyệt),
 * để người có thẩm quyền nhìn thấy ngay nhân sự đang bận ở dự án nào, bao nhiêu %,
 * từ ngày nào đến ngày nào — thay vì chỉ nhận thông báo lỗi khi đã vượt 100%.
 *
 * Các con số ở đây được tính bằng ĐÚNG logic checkCapacity() nên luôn khớp với
 * quyết định chặn/không chặn của backend.
 */
@Data
@Builder
public class CandidateWorkloadDto {

    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    private String jobLevelName;

    /** % đã bị chiếm bởi các phân bổ GIAO thời gian với yêu cầu này. */
    private BigDecimal usedPercent;

    /** % mà yêu cầu này cần thêm. */
    private BigDecimal requestPercent;

    /** 100 - usedPercent (không âm). */
    private BigDecimal remainingPercent;

    /** usedPercent + requestPercent <= 100 và không trùng phân bổ trong cùng dự án. */
    private boolean available;

    /** Vì sao không chọn được (null nếu chọn được) — hiển thị nguyên văn cho TL/PM. */
    private String blockReason;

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
