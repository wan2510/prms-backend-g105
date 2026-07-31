package com.g105.prms_backend.model.dto.requirement;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Body do RESOURCE_MANAGER gửi lên khi kho nguồn lực không còn người rảnh để
 * đáp ứng nhu cầu, nên nhu cầu đó phải chuyển thành yêu cầu tuyển dụng
 * (hiring request) gửi cho HR và DIRECTOR.
 *
 * <p>Vị trí trong luồng: đây là bước MỞ ĐẦU luồng tuyển dụng. Endpoint
 * {@code POST /api/hiring-requirements} (chỉ role RESOURCE_MANAGER) nhận DTO
 * này và tạo bản ghi hiring_request ở trạng thái PENDING. Sau đó DIRECTOR
 * duyệt ngân sách qua {@code PATCH /api/hiring-requirements/{id}/decision},
 * rồi HR chốt kết quả tuyển qua {@code PATCH .../hr-status}.</p>
 *
 * <p>LƯU Ý VỀ CẤU TRÚC DỮ LIỆU: bảng hiring_request không có cột riêng cho
 * tiêu đề, độ ưu tiên, hạn cần người và dự án. Service gộp bốn thông tin đó
 * cùng phần diễn giải thành MỘT chuỗi nhiều dòng rồi ghi vào cột {@code reason}.
 * Do đó các field {@code title}, {@code priority}, {@code neededBy},
 * {@code projectId} chỉ tồn tại ở tầng DTO để giữ nguyên hợp đồng với FE, chứ
 * không map 1-1 sang cột trong DB; người đọc sau đừng đi tìm cột tương ứng.</p>
 *
 * UC-49 request fields (SCR-25 "Create Hiring Request"). Field shape kept
 * identical to the existing FE contract; validation added per the UCS:
 * BR-01 (positive headcount, >=1 required skillset), AF-01 (justification
 * required), AF-02 (confirmDuplicate acknowledges a duplicate PENDING request).
 */
@Data
public class CreateResourceRequirementRequest {

    /** Tiêu đề ngắn; không có cột riêng, được nhồi vào dòng đầu của chuỗi `reason`. */
    @Size(max = 200)
    private String title;

    /** Dự án phát sinh nhu cầu; cũng chỉ được ghi vào chuỗi `reason` chứ không phải FK. */
    private Long projectId;

    /** Bắt buộc vì tuyển dụng phải gắn với một vị trí công việc cụ thể thì HR mới đăng tin được. */
    @NotNull(message = "Vị trí công việc là bắt buộc")
    private Integer jobPositionId;

    /** Optional desired level — hiring_request.job_level_id (nullable FK). */
    private Integer jobLevelId;

    /** Hạn cần có người; cũng nằm trong chuỗi `reason` gộp, dùng để HR ước lượng độ gấp. */
    private LocalDate neededBy;

    /** Số người cần tuyển, phải >= 1 vì một yêu cầu tuyển 0 người là vô nghĩa.
     *  UC-49 BR-01: positive integer. */
    @Min(value = 1, message = "Số lượng phải là số nguyên dương")
    private int headcount;

    /** Bắt buộc: DIRECTOR duyệt ngân sách dựa trên phần diễn giải này, nên không cho để trống.
     *  Đây là phần nội dung chính được ghép vào cuối chuỗi `reason`.
     *  UC-49 AF-01: justification is required to submit a hiring request. */
    @NotBlank(message = "Justification is required to submit a hiring request.")
    @Size(max = 1000)
    private String justification;

    /** Độ ưu tiên dạng chuỗi tự do; service viết hoa và mặc định MEDIUM nếu bỏ trống. */
    private String priority; // HIGH, MEDIUM, LOW

    /** Phải có ít nhất một kỹ năng: HR cần biết tuyển người biết gì thì mới lọc được hồ sơ.
     *  Tên kỹ năng được đối chiếu với từ điển Skillset đang active, sai tên sẽ bị từ chối.
     *  UC-49 BR-01: at least one required Skillset (matched by name). */
    @NotEmpty(message = "Chọn ít nhất một kỹ năng yêu cầu")
    private List<SkillRequestDto> skills;

    /**
     * Cờ xác nhận "tôi biết là trùng nhưng vẫn muốn tạo". Lần gửi đầu để false;
     * nếu chính RM này đã có yêu cầu PENDING cho cùng vị trí, hệ thống chặn mềm
     * (trả 409) để tránh tuyển trùng đầu người. RM gửi lại với cờ = true thì
     * yêu cầu trùng được tạo có chủ đích.
     *
     * UC-49 AF-02 — a duplicate PENDING request for the same position returns
     * 409 with a warning; resubmitting with confirmDuplicate=true proceeds.
     */
    private boolean confirmDuplicate;

    /**
     * Một dòng kỹ năng yêu cầu trong biểu mẫu. Giữ nguyên hình dạng FE đang gửi;
     * ở tầng service chỉ {@code skillName} được dùng để tra từ điển Skillset,
     * còn {@code level}/{@code quantity} mang tính mô tả cho HR đọc.
     */
    @Data
    public static class SkillRequestDto {
        /** Bắt buộc và phải khớp tên một Skillset đang active, nếu không sẽ báo lỗi 404. */
        @NotBlank(message = "Tên kỹ năng là bắt buộc")
        private String skillName;
        private String level;
        private int quantity;
    }
}
