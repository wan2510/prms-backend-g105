package com.g105.prms_backend.model.dto.auth;

import lombok.Builder;
import lombok.Data;

/**
 * Kết quả đăng nhập thành công trả về cho FE (BE → FE), dùng chung cho cả 7 vai
 * trò.
 *
 * <p>Dùng ở bước ngay sau khi xác thực mật khẩu: FE lưu token để đính kèm vào
 * mọi lời gọi sau đó, đồng thời dựa vào role để dựng menu và điều hướng người
 * dùng về đúng màn hình làm việc của vai trò họ.</p>
 *
 * <p>Endpoint: {@code POST /api/auth/login}.</p>
 *
 * <p>Chỉ trả về khi tài khoản ở trạng thái ACTIVE — tài khoản bị khoá hoặc chưa
 * kích hoạt sẽ nhận lỗi chứ không nhận DTO này.</p>
 */
@Data @Builder
public class LoginResponse {
    /** JWT đã ký, mang sẵn username, role, staffId và tên hiển thị để BE không
     *  phải tra lại DB ở mỗi request. */
    String token;
    /** Mã vai trò (ADMIN, DIRECTOR, HR, RESOURCE_MANAGER, PROJECT_MANAGER,
     *  TEAM_LEAD, STAFF) — FE dùng để dựng menu, còn quyền thật vẫn do BE kiểm
     *  tra lại ở từng endpoint. */
    String role;
    String fullName;
    /** Id tài khoản đăng nhập. */
    String userId;
    /** Id hồ sơ nhân sự gắn với tài khoản, để rỗng nếu tài khoản không gắn hồ sơ
     *  nào (ví dụ tài khoản quản trị thuần). Các luồng nghiệp vụ như phân bổ,
     *  nghỉ phép, timesheet đều làm việc theo id này chứ không theo userId. */
    String staffId;
    /** Chữ cái đầu của họ tên, tính sẵn ở BE để FE vẽ ảnh đại diện chữ mà không
     *  cần tự cắt chuỗi. */
    String avatar;
}