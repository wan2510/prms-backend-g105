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
 */
@Data
public class CreateAllocationRequestReq {

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /** Tuỳ chọn: cần người cho 1 task cụ thể. */
    private Long taskId;

    /** TL phụ trách yêu cầu — chỉ TL này thấy & chọn người. Null = mọi TL đều thấy. */
    private Integer assignedTlStaffId;

    // ── Cách gửi cũ (1 vị trí duy nhất) — vẫn dùng được ──
    private Integer jobPositionId;
    private Integer jobLevelId;
    private List<Integer> skillIds;
    private Integer quantity;

    // ── Cách gửi mới: nhiều vị trí trong cùng 1 yêu cầu ──
    private List<PositionLine> lines;

    @NotNull(message = "effortPercent là bắt buộc")
    private BigDecimal effortPercent; // effort MẶC ĐỊNH cho mỗi người; 0 < e <= 100

    @NotNull(message = "startDate là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "endDate là bắt buộc")
    private LocalDate endDate;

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
