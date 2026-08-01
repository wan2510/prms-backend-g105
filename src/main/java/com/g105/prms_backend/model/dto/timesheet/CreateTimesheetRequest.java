package com.g105.prms_backend.model.dto.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body do STAFF gửi khi chấm công cho một ngày làm việc trên một dự án:
 * {@code POST /api/timesheets} (chỉ role STAFF).
 *
 * <p>Vị trí trong luồng: bước mở đầu của luồng timesheet. Bản ghi tạo ra ở
 * trạng thái SUBMITTED (chờ duyệt); nhân viên còn tự xóa được chừng nào chưa
 * ai duyệt, sau đó TL hoặc PM mới ra quyết định.</p>
 *
 * <p>Hai ràng buộc nghiệp vụ kiểm ở service, không thể diễn tả bằng annotation:
 * nhân viên chỉ ghi giờ cho dự án mình có phân công, và mỗi cặp
 * nhân sự - dự án - ngày chỉ có duy nhất một bản ghi (gửi trùng trả 409).</p>
 */
@Data
public class CreateTimesheetRequest {

    /** Bắt buộc: giờ công luôn phải quy về một dự án cụ thể để tính chi phí. */
    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    /** Ngày công được chấm; cùng với dự án tạo thành khóa chống ghi trùng. */
    @NotNull(message = "Ngày làm việc là bắt buộc")
    private LocalDate workDate;

    /**
     * Số giờ làm trong ngày, chặn trong khoảng lớn hơn 0 và tối đa 24 — ghi 0
     * giờ thì bản ghi vô nghĩa, còn quá 24 giờ là bất khả thi trong một ngày.
     */
    @NotNull(message = "Số giờ là bắt buộc")
    @DecimalMin(value = "0.0", inclusive = false, message = "Số giờ phải lớn hơn 0")
    @DecimalMax(value = "24.0", message = "Số giờ không vượt quá 24")
    private BigDecimal loggedHours;

    /** Mô tả công việc đã làm, để người duyệt có căn cứ đối chiếu số giờ khai. */
    @Size(max = 500)
    private String note;
}
