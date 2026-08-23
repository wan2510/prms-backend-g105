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
 *
 * <p>PROJECT_MANAGER gửi (FE → BE), ở bước sửa lại yêu cầu khi nó còn ở trạng
 * thái SUBMITTED/PENDING — tức TL chưa gửi ứng viên nào lên. Khi yêu cầu đã sang
 * REVIEWED thì đã có một người bị "giữ chỗ" theo đúng vị trí, khoảng thời gian
 * và effort cũ, nên sửa các thông số đó sẽ làm quyết định của TL mất căn cứ; lúc
 * này PM chỉ còn hai lựa chọn là duyệt hoặc từ chối.</p>
 *
 * <p>Cố tình KHÔNG có `projectId` (đổi dự án là đổi chủ sở hữu và đổi cả căn cứ
 * kiểm tra trùng phân bổ) và KHÔNG có danh sách nhiều vị trí `lines`/`quantity`
 * (một yêu cầu đã tách ra ứng với đúng một người, sửa nhiều vị trí một lúc sẽ
 * không biết áp vào yêu cầu nào).</p>
 *
 * <p>DTO này ĐÃ được sử dụng: {@code AllocationRequestController} có endpoint sửa
 * yêu cầu nhận nó, xử lý ở {@code AllocationRequestService}. (Ghi chú cũ nói
 * "chưa có controller/service nào nhận DTO này" là sai và đã được gỡ bỏ.)</p>
 */
@Data
public class UpdateAllocationRequestReq {

    /** Tuỳ chọn: đổi/gỡ task cụ thể cần người (null = gỡ liên kết task). */
    private Long taskId;

    /** Tuỳ chọn: cột mốc (milestone) của dự án (null = gỡ liên kết). */
    private Long milestoneId;

    /** Tuỳ chọn: hạng mục phạm vi (scope item) của dự án (null = gỡ liên kết). */
    private Long scopeId;

    private Integer jobPositionId;
    private Integer jobLevelId;
    /** Kỹ năng bắt buộc sau khi sửa; gửi lên là thay thế toàn bộ danh sách cũ
     *  chứ không cộng thêm. */
    private List<Integer> skillIds;

    /**
     * Bắt buộc kể cả khi sửa: số GIỜ kế hoạch cần cho người này. Gửi thiếu sẽ làm
     * yêu cầu mất phần công suất cần dùng và không tính được tải của ứng viên.
     *
     * <p>Như lúc tạo, %effort là giá trị hệ thống tự sinh từ số giờ này cùng cặp
     * ngày bên dưới, không phải thứ người dùng nhập.
     */
    @NotNull(message = "Số giờ kế hoạch là bắt buộc")
    private BigDecimal plannedHours;

    /** Bắt buộc vì lý do tương tự: khoảng thời gian là căn cứ duy nhất để xác
     *  định các phân bổ giao nhau, không được để yêu cầu rơi vào trạng thái
     *  không có mốc ngày sau khi sửa. */
    @NotNull(message = "startDate là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "endDate là bắt buộc")
    private LocalDate endDate;

    private String requestNote;
}
