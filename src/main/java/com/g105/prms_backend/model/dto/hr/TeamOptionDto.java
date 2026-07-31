package com.g105.prms_backend.model.dto.hr;

import lombok.Builder;
import lombok.Data;

/**
 * Shape rút gọn (id + tên) của một team, dùng để đổ dữ liệu cho ô chọn team.
 *
 * <p>Backend gửi cho HR, RESOURCE_MANAGER và TEAM_LEAD; HR dùng khi gán team cho
 * nhân viên trong form thêm/sửa hồ sơ, RM/TL dùng khi lọc danh sách nhân sự.
 * Controller chỉ lấy các team chưa bị xoá mềm, sắp xếp theo tên.</p>
 *
 * <p>Endpoint: GET /api/hr/staff/teams.</p>
 */
@Data
@Builder
public class TeamOptionDto {
    Integer id;
    String name;
}
