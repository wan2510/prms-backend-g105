package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * SCR-49 — PM sửa lại một yêu cầu nguồn lực khi TL chưa gửi ứng viên.
 *
 * Khác {@link CreateAllocationRequestReq}: create nhận danh sách `lines` rồi tách
 * thành N yêu cầu (mỗi yêu cầu 1 người), còn ở đây mỗi lần chỉ sửa ĐÚNG MỘT yêu
 * cầu đã tồn tại — nên không có `lines` và không có `quantity`.
 *
 * `projectId` không sửa được: dự án quyết định PM nào sở hữu yêu cầu, đổi dự án
 * đồng nghĩa với tạo yêu cầu mới.
 */
@Data
public class UpdateAllocationRequestReq {

    /** Tuỳ chọn: đổi/gỡ task cụ thể cần người (null = gỡ liên kết task). */
    private Long taskId;

    /** TL phụ trách. Null = không chỉ định, mọi TL đều thấy. */
    private Integer assignedTlStaffId;

    private Integer jobPositionId;
    private Integer jobLevelId;
    private List<Integer> skillIds;

    @NotNull(message = "effortPercent là bắt buộc")
    private BigDecimal effortPercent;

    @NotNull(message = "startDate là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "endDate là bắt buộc")
    private LocalDate endDate;

    private String requestNote;
}
