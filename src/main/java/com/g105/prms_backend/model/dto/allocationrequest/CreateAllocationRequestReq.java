package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * SCR-49 — PM tạo yêu cầu nguồn lực.
 *
 * Một yêu cầu có thể cần NHIỀU vị trí khác nhau (ví dụ: 1 BA + 2 Dev). Vì bảng
 * allocation_request chỉ có 1 job_position_id / 1 job_level_id cho mỗi dòng (KHÔNG
 * đổi schema), FE gửi lên danh sách `lines`, mỗi dòng là một "nhu cầu" riêng và BE
 * tách thành từng AllocationRequest (mỗi request 1 người).
 *
 * Các trường cấp cao (jobPositionId/jobLevelId/quantity/skillIds/assignedTlStaffId)
 * vẫn được giữ để KHÔNG phá API cũ: nếu `lines` rỗng thì BE tự dựng 1 dòng từ chúng.
 *
 * <p>PROJECT_MANAGER gửi (FE → BE) ở BƯỚC ĐẦU TIÊN của luồng xin nhân sự. Yêu
 * cầu tạo ra ở trạng thái SUBMITTED, sau đó về tay TL phụ trách để chọn người,
 * rồi mới quay lại PM duyệt. PM vẫn sửa hoặc huỷ được chừng nào TL chưa gửi
 * ứng viên.</p>
 *
 * <p>Endpoint: {@code POST /api/pm/allocation-requests} (yêu cầu quyền
 * PROJECT_MANAGER; danh sách TL để chọn lấy từ
 * {@code GET /api/pm/allocation-requests/team-leads}).</p>
 */
@Data
public class CreateAllocationRequestReq {

    /** Bắt buộc: dự án quyết định PM nào sở hữu yêu cầu và là căn cứ để kiểm
     *  tra ứng viên có bị trùng phân bổ trong chính dự án này hay không. */
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /** Tuỳ chọn: cần người cho 1 task cụ thể. */
    private Long taskId;

    /** TL phụ trách yêu cầu — chỉ TL này thấy & chọn người. Null = mọi TL đều thấy. */
    private Integer assignedTlStaffId;

    // ── Cách gửi cũ (1 vị trí duy nhất) — vẫn dùng được ──
    private Integer jobPositionId;
    private Integer jobLevelId;
    /** Kỹ năng bắt buộc của vị trí; TL dùng để lọc người trong team có skillset
     *  phù hợp. */
    private List<Integer> skillIds;
    /** Số người cần cho vị trí này — BE tách thành đúng bấy nhiêu yêu cầu, mỗi
     *  yêu cầu một người, để TL chọn và PM duyệt độc lập từng người. */
    private Integer quantity;

    // ── Cách gửi mới: nhiều vị trí trong cùng 1 yêu cầu ──
    private List<PositionLine> lines;

    /** Bắt buộc: đây là phần công suất sẽ chiếm của ứng viên, thiếu nó thì không
     *  tính được người được chọn có vượt trần 100% hay không. */
    @NotNull(message = "effortPercent là bắt buộc")
    private BigDecimal effortPercent; // effort MẶC ĐỊNH cho mỗi người; 0 < e <= 100

    /** Bắt buộc: mọi phép so tải đều dựa trên phần GIAO NHAU về thời gian, không
     *  có mốc ngày thì không xác định được ai đang bận trùng với yêu cầu. BE còn
     *  bắt khoảng thời gian này phải nằm trong lịch của task/dự án. */
    @NotNull(message = "startDate là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "endDate là bắt buộc")
    private LocalDate endDate;

    /** Mô tả thêm nhu cầu cho TL hiểu (bối cảnh, yêu cầu mềm) — TL đọc khi tìm
     *  người phù hợp. */
    private String requestNote;

    /**
     * Một "dòng nhu cầu": cần {quantity} người ở vị trí {jobPositionId} / cấp
     * {jobLevelId}. Các trường null sẽ kế thừa giá trị cấp cao của yêu cầu.
     */
    @Data
    public static class PositionLine {
        private Integer jobPositionId;
        private Integer jobLevelId;
        private Integer quantity;
        private BigDecimal effortPercent;   // null → dùng effortPercent chung
        private List<Integer> skillIds;     // null/rỗng → dùng skillIds chung
        private Integer assignedTlStaffId;  // null → dùng assignedTlStaffId chung
    }
}
