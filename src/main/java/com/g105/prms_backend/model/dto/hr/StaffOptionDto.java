package com.g105.prms_backend.model.dto.hr;

import lombok.Builder;
import lombok.Data;

/**
 * SCR-30 — shape rút gọn cho ô chọn "Người được giao" khi PM gán task.
 * Chỉ chứa id + tên; KHÔNG lộ các field nhạy cảm của StaffMemberDto
 * (email, phone, hợp đồng, ngày vào/ra, role, skill...).
 */
@Data
@Builder
public class StaffOptionDto {
    Integer id;
    String fullName;
}
