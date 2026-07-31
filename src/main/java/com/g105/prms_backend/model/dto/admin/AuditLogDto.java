package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;

/**
 * Một dòng nhật ký hệ thống (audit log) trả về cho ADMIN xem (BE → FE, chỉ đọc).
 *
 * <p>Dùng ở bước tra soát: khi cần biết ai đã đổi trạng thái một yêu cầu, một
 * tài khoản hay một danh mục, ADMIN lọc nhật ký theo entity/hành động/khoảng
 * thời gian. Đây là bản chiếu phẳng của bảng audit_log — các service nghiệp vụ
 * (allocation request, leave request, skill request...) đều ghi vào bảng này
 * như một side effect, nên DTO cố tình giữ kiểu chuỗi chung cho mọi loại entity.</p>
 *
 * <p>Endpoint: {@code GET /api/admin/audit-logs} (yêu cầu quyền ADMIN).</p>
 */
@Data @Builder
public class AuditLogDto {
    Long           auditId;
    /** Người thực hiện hành động (tài khoản đăng nhập lúc đó), không phải người bị tác động. */
    Integer        actorUserId;
    /** Tên loại đối tượng bị tác động, ví dụ "AllocationRequest", "UserAccount". */
    String         entityType;
    /** Khoá chính của đối tượng, lưu dạng chuỗi vì mỗi bảng một kiểu id khác nhau. */
    String         entityId;
    /** Hành động nghiệp vụ, ví dụ LOGIN, APPROVE, SEND_CANDIDATE... */
    String         action;
    /** Giá trị trước khi thay đổi, lưu dạng chuỗi JSON (thường là {"status":"..."}). */
    String         oldValue;
    /** Giá trị sau khi thay đổi, cùng quy ước JSON với oldValue. */
    String         newValue;
    String         ipAddress;
    OffsetDateTime timestamp;
}
