package com.g105.prms_backend.model.dto.allocation;



import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload tạo TRỰC TIẾP một dòng phân bổ nhân sự vào dự án (gán người vào dự án
 * mà không đi qua luồng yêu cầu nguồn lực của PM/TL).
 *
 * <p>Vai trò dự kiến gửi là RESOURCE_MANAGER — người duy nhất được can thiệp
 * thẳng vào cấu trúc phân công. Bước tương ứng là xếp người thủ công khi RM đã
 * biết chắc ai vào dự án nào, khác với luồng thông thường: PM tạo yêu cầu → TL
 * chọn ứng viên → PM duyệt rồi hệ thống mới sinh allocation.</p>
 *
 * <p>Lưu ý khi bảo trì: hiện KHÔNG có controller/service nào trong backend nhận
 * DTO này, nên chưa xác định được endpoint thực tế; các thay đổi phân công đang
 * đi qua nhóm endpoint {@code /api/assignments}.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateAllocationRequest {
    @NotNull(message = "Nhân viên không được để trống")
    private Integer staffId;
    
    @NotNull(message = "Dự án không được để trống")
    private Long projectId;
    
    /** Bắt buộc: không có khoảng thời gian thì không tính được tải giao nhau,
     *  mọi kiểm tra vượt công suất và trùng phân bổ đều dựa trên cặp ngày này. */
    @NotBlank(message = "Ngày bắt đầu không được để trống")
    private String startDate;
    
    @NotBlank(message = "Ngày kết thúc không được để trống")
    private String endDate;
    
    /**
     * % công suất dành cho dự án. Chặn dưới 1% vì phân bổ 0% là vô nghĩa (không
     * chiếm chỗ nhưng vẫn chiếm một dòng phân công). Trần 200% cố tình cao hơn
     * mốc 100%: quy tắc nghiệp vụ cho phép ghi nhận trường hợp quá tải rồi mới
     * sinh conflict case để RM xử lý, thay vì chặn cứng ngay ở tầng nhập liệu.
     */
    @Min(value = 1, message = "Allocation tối thiểu là 1%")
    @Max(value = 200, message = "Allocation tối đa là 200%")
    private int allocationPercent;
    
    /** Vai trò của nhân sự trong dự án, ghi tự do để mô tả (không phải role
     *  phân quyền của hệ thống). */
    private String role;
}