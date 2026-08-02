package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body do STAFF gửi khi nhận hoặc từ chối lịch đánh giá mà TL đã hẹn cho mình:
 * {@code PATCH /api/evaluation-schedules/{id}/respond} (chỉ role STAFF, và chỉ
 * cho lịch gửi đúng cho chính mình).
 *
 * <p>Vị trí trong luồng: ngay sau khi TL lập lịch. Chỉ lịch còn PENDING mới
 * phản hồi được. Nhận lịch (ACCEPT) mở khóa bước TL ghi kết quả; từ chối
 * (DECLINE) đưa yêu cầu kỹ năng gắn kèm quay lại PENDING để hẹn lại lịch
 * khác.</p>
 *
 * UC-42 request fields: decision (Accept | Decline) + optional reason.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RespondScheduleRequest {

    /**
     * Chỉ hai giá trị ACCEPT/DECLINE — đây là động từ hành động, không phải
     * trạng thái; service mới quy đổi sang status ACCEPTED/DECLINED của lịch.
     */
    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "ACCEPT|DECLINE", message = "Quyết định phải là ACCEPT hoặc DECLINE")
    private String decision;

    /** Chỉ được lưu khi từ chối, để TL biết vì sao mà hẹn lại cho phù hợp. */
    @Size(max = 300, message = "Lý do tối đa 300 ký tự")
    private String reason;
}
