package com.g105.prms_backend.model.dto.hr;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-30 — shape rút gọn cho ô chọn "Người được giao" khi PM gán task.
 * Chỉ chứa id + tên; KHÔNG lộ các field nhạy cảm của StaffMemberDto
 * (email, phone, hợp đồng, ngày vào/ra, role, skill...).
 *
 * <p>Backend gửi cho PROJECT_MANAGER ở bước PM tạo/giao task và cần chọn người
 * thực hiện; service chỉ trả về nhân sự đang ACTIVE vì người đã nghỉ không thể
 * nhận việc mới.</p>
 *
 * <p>Endpoint: GET /api/hr/staff/options — chỉ PROJECT_MANAGER.</p>
 */
@Data
@Builder
public class StaffOptionDto {
    Integer id;
    String fullName;
}
