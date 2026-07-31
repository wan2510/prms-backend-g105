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
 *
 * <p>Vị trí trong luồng xin nhân sự: DTO này xuất hiện đúng ở hai điểm ra quyết
 * định về con người. Bước TL chọn ứng viên (yêu cầu đang SUBMITTED) — TL xem cả
 * team ai còn trống bao nhiêu để gửi lên PM. Bước PM duyệt (yêu cầu đang
 * REVIEWED) — PM xem tải của đúng ứng viên TL đã gửi trước khi bấm duyệt.</p>
 *
 * <p>Endpoint: {@code GET /api/tl/allocation-requests/{id}/candidates} (quyền
 * TEAM_LEAD, trả về các ứng viên trong team) và
 * {@code GET /api/pm/allocation-requests/{id}/candidates} (quyền
 * PROJECT_MANAGER, trả về ứng viên đang chờ duyệt).</p>
 *
 * <p><b>Hai loại lý do không chọn được — bản chất khác hẳn nhau:</b></p>
 * <ul>
 *   <li><b>Trùng phân bổ trong CHÍNH dự án đang xin (chặn cứng)</b> — ứng viên
 *       đã có phân bổ vào đúng dự án này với khoảng thời gian giao nhau. Đây là
 *       sự trùng lặp về bản chất: cùng một người không thể được xếp hai lần vào
 *       cùng một dự án trong cùng quãng thời gian, giảm effort hay đổi vị trí
 *       cũng không làm nó hợp lệ. Có gửi lên thì PM cũng sẽ từ chối, nên phải
 *       nhìn thấy ngay ở bước TL chọn người.</li>
 *   <li><b>Vượt trần công suất (vấn đề định lượng)</b> — người đó đang bận ở các
 *       dự án KHÁC và cộng thêm phần trăm của yêu cầu này thì quá 100%. Đây chỉ
 *       là chuyện con số: giảm effortPercent, rút ngắn khoảng thời gian, hoặc
 *       chờ một phân bổ khác kết thúc là chọn được người đó. Ngoài ra tình trạng
 *       quá tải không phải điều cấm tuyệt đối của hệ thống: khi đã phân bổ mà
 *       một nhân sự bị vượt ngưỡng, hệ thống sinh conflict case để RM/PM/TL bàn
 *       cách xử lý chứ không xoá phân bổ đi.</li>
 * </ul>
 * <p>Cả hai loại đều làm {@code available = false}; muốn biết rơi vào loại nào
 * thì đọc {@code blockReason} — chuỗi này được hiển thị nguyên văn cho người
 * dùng nên phải tự nó nói rõ nguyên nhân.</p>
 */
@Data
@Builder
public class CandidateWorkloadDto {

    private Integer staffId;
    private String fullName;
    private String jobPositionName;
    private String jobLevelName;

    /**
     * % đã bị chiếm bởi các phân bổ GIAO thời gian với yêu cầu này.
     * Chỉ cộng phần giao nhau về thời gian: một người bận 100% ở quý sau không
     * ảnh hưởng gì tới yêu cầu của quý này.
     */
    private BigDecimal usedPercent;

    /** % mà yêu cầu này cần thêm. */
    private BigDecimal requestPercent;

    /**
     * 100 - usedPercent (không âm).
     * Tính sẵn ở BE để TL nhìn ra ngay còn bao nhiêu chỗ trống; kẹp về 0 thay vì
     * để số âm vì "âm 20% công suất" không có nghĩa với người dùng.
     */
    private BigDecimal remainingPercent;

    /**
     * usedPercent + requestPercent &lt;= 100 và không trùng phân bổ trong cùng dự án.
     * Cờ kết luận cho FE: false thì không được gửi/duyệt người này. Cờ này gộp
     * cả hai loại lý do (trùng dự án và vượt trần công suất), muốn phân biệt thì
     * đọc blockReason.
     */
    private boolean available;

    /**
     * Vì sao không chọn được (null nếu chọn được) — hiển thị nguyên văn cho TL/PM.
     * Phân biệt hai loại chặn: câu về "phân bổ trùng thời gian trong chính dự án
     * này" là trùng lặp không thể hoá giải, còn câu về phần trăm vượt 100% chỉ
     * là quá tải và có thể xử lý bằng cách giảm effort hoặc đổi khoảng thời gian.
     */
    private String blockReason;

    /**
     * Các nhiệm vụ đang chồng lịch với khoảng thời gian của yêu cầu.
     * Đây là phần "bằng chứng" đi kèm con số: TL/PM thấy rõ vì sao người này bận
     * và có thể tự cân nhắc dự án nào nhường được.
     */
    private List<BusyItem> busyItems;

    /** Một nhiệm vụ đang chiếm thời gian của nhân sự. */
    @Data
    @Builder
    public static class BusyItem {
        /**
         * ALLOCATION = đã phân bổ chính thức; PENDING_REQUEST = đang chờ PM duyệt.
         * Phải tách hai loại vì PENDING_REQUEST mới chỉ là chỗ đang bị "giữ" bởi
         * một yêu cầu khác đã có ứng viên nhưng PM chưa duyệt: nếu yêu cầu kia bị
         * từ chối thì chỗ đó được trả lại, còn ALLOCATION thì đã chắc chắn chiếm.
         */
        private String kind;
        private Long projectId;
        private String projectName;
        private BigDecimal effortPercent;
        private LocalDate startDate;
        private LocalDate endDate;
        /** Trạng thái của phân bổ hoặc của yêu cầu đang giữ chỗ (ví dụ REVIEWED),
         *  giúp người xem đoán được chỗ này có khả năng được giải phóng không. */
        private String status;
    }
}
