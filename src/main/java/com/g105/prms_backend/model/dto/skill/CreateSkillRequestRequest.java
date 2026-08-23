package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body do STAFF gửi để xin cập nhật/nâng một kỹ năng của chính mình.
 *
 * <p>Đây là BƯỚC MỞ ĐẦU của luồng kỹ năng: {@code POST /api/skill-requests}
 * (chỉ role STAFF) tạo bản ghi ở trạng thái PENDING. Sau đó HR xem xét, TL lập
 * lịch đánh giá (evaluation schedule) rồi ghi kết quả, cuối cùng HR ra quyết
 * định áp dụng hay từ chối.</p>
 *
 * <p>Một nhân viên chỉ được có một yêu cầu đang mở cho MỘT kỹ năng; gửi trùng
 * sẽ bị trả 409 để tránh nhiều luồng đánh giá song song cho cùng kỹ năng.</p>
 *
 * UC-05 request fields: skill/level requested, justification, optional evidence.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSkillRequestRequest {

    /** Bắt buộc và phải trỏ tới kỹ năng còn active trong từ điển, vì kỹ năng đã ngừng dùng thì không nên đánh giá thêm. */
    @NotNull(message = "Chọn ít nhất một kỹ năng để cập nhật")
    private Integer skillsetId;

    /** Target level mong muốn — BẮT BUỘC (khớp DB target_level_id NOT NULL, UC-05). */
    @NotNull(message = "Chọn level mong muốn cho yêu cầu nâng kỹ năng")
    private Integer requestedLevelId;

    /** Bắt buộc: HR và TL dựa vào phần trình bày này để quyết định có mở đánh giá hay không. */
    @NotBlank(message = "Lý do là bắt buộc")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String justification;

    /** Tùy chọn: dẫn chứng (chứng chỉ, link dự án...) dạng văn bản ngắn, giới hạn theo độ dài cột trong DB. */
    @Size(max = 255, message = "Bằng chứng tối đa 255 ký tự")
    private String evidence;
}
